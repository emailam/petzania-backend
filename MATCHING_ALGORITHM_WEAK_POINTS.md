# Partner Matching Algorithm — Weak Points

**Scope:** Current pet partner matchmaking (feed ranking + request/accept flow)  
**Code:** `MatchmakingService`, `PartnerFeedCache`, `PetPartnerProfileRepository.findRankedCandidateIds`  
**Branch:** `introducing-soft-deletion`

This doc lists **weaknesses only** (for product/engineering follow-up). The algorithm is still fine as an MVP baseline.

---

## How ranking works today (context)

**Hard filters:** same species, opposite gender, active profile, not same owner, not blocked, neither pet has an active match, no pending request either way.

**Score (higher = shown first):**
- Proximity: up to **100** → `100 - distanceKm` (floored at 0; ≥100 km contributes 0)
- Same breed: **+20** if exact case-insensitive breed string match
- Age closeness: up to **+15** → `15 - |Δ years|` (floored at 0)

Distance uses **owner** lat/lng on `users`, not a pet-specific location.

---

## Weak points

### 1. Ranking is very basic
**Problem:** Only distance + exact breed + age. Ignores bio, photos, activity, vaccines, past match success, owner preferences, etc.  
**Why it hurts:** Feeds feel generic; hard to differentiate pets beyond “nearby same breed.”  
**Where:** `PetPartnerProfileRepository.findRankedCandidateIds` score expression.

### 2. No hard distance cutoff
**Problem:** Far candidates still appear; proximity weight just goes to 0 after ~100 km.  
**Why it hurts:** Users may see irrelevant long-distance pets.  
**Where:** same SQL `ORDER BY` (no `HAVING`/`WHERE` on max km).

### 3. Breed matching is brittle
**Problem:** Exact string match only (`Lab` ≠ `Labrador`, typos don’t match).  
**Why it hurts:** Missed “same breed” boost; uneven ranking quality.  
**Where:** `lower(p.breed) = lower(:breed)`.

### 4. Reject / cancel has no memory
**Problem:** Rejected or cancelled pets are **not** excluded from future feeds.  
**Why it hurts:** Same candidates keep coming back; feels spammy.  
**Where:** Feed SQL filters pending/active match only — not `REJECTED`/`CANCELLED` history.

### 5. Feed cache can serve stale candidates
**Problem:** Ranked ID list cached **15 minutes** per viewer pet. Eviction happens for the two pets on request/accept/reject/cancel/end — **not** on profile deactivate, new opt-ins globally, block create, or location change.  
**Why it hurts:**
- New pets invisible to others until TTL/refresh  
- Deactivated pets can still appear in a cached list  
**Where:** `PartnerFeedCache`; `CommonConstants.PARTNER_FEED_CACHE_TTL_SECONDS` (900); `MatchmakingService.getFeed` hydrate does not re-check `active` on cached IDs.

### 6. Cache key ignores ranking inputs
**Problem:** Cache key is **viewer pet id only**. Lat/lng, breed, age are passed into compute but not part of the key (frozen list by design).  
**Why it hurts:** If owner location/pet details change, feed stays old until TTL/evict/refresh.  
**Where:** `PartnerFeedCache.rankedCandidateIds`.

### 7. Full candidate list ranked with no SQL LIMIT
**Problem:** On cache miss, SQL ranks **all** matching candidates into one list, then pages in memory.  
**Why it hurts:** Fine for small MVP; gets slow/expensive as the partner pool grows.  
**Where:** `findRankedCandidateIds` + `getFeed` subList paging.

### 8. Default / missing location skews “nearby”
**Problem:** Users default lat/lng to `0.0` / `0.0`. Conversion treats `(0,0)` as no location for display, but SQL haversine still runs on those values for scoring.  
**Why it hurts:** Pets with unset location cluster toward the same bogus point and pollute proximity ranking.  
**Where:** `User` defaults; scoring SQL; `MatchmakingConversionService` display haversine.

### 9. Bio is unused in discovery
**Problem:** Partner profile `bio` is stored but not used in ranking or candidate DTO for feed.  
**Why it hurts:** Owners write bio; discovery doesn’t benefit.  
**Where:** profile upsert vs `PartnerCandidateDTO` mapping.

### 10. No owner preference knobs
**Problem:** No filters for max distance, age range, breed preference list, “males only already handled but nothing else.”  
**Why it hurts:** One-size-fits-all feed; less control → more skip/reject.  
**Where:** no preference model/API.

### 11. Soft-delete / match cleanup gap (correctness)
**Problem:** Soft-deleting a user/pet does not end active `pet_matches` / clean partner requests. Surviving pet can stay permanently “already matched.”  
**Why it hurts:** Matching becomes broken for the other pet (product-breaking).  
**Where:** `UserDeletionOrchestrator` (no partner cleanup); `PetMatchRepository.existsActiveByPet`.  
**Also listed in:** `IMMEDIATE_FIXES_BY_MODULE.md` (P0).

### 12. Opposite-direction pending race (edge case)
**Problem:** Unique pending index is per `(from_pet, to_pet)` direction; simultaneous opposite requests can both succeed under rare races.  
**Why it hurts:** Confusing double-pending state / extra notifications.  
**Where:** `MatchmakingService.createRequest`; `V37` `uq_partner_request_pending_pair`.

### 13. No quality / safety signals
**Problem:** No ranking signal for verified owner, complete vaccine docs, profile photo present, report history, etc.  
**Why it hurts:** Low-quality or incomplete profiles ranked the same as strong ones (except via distance/breed/age).  
**Where:** scoring SQL only.

### 14. Monogamy is pet-level only (product constraint)
**Problem:** One active match per pet (by design). No multi-partner or “open to multiple” mode.  
**Why it hurts:** Only a weakness if product wants otherwise; otherwise it’s intentional. Documented so product doesn’t assume swipe-style multi-match.  
**Where:** partial unique indexes on active matches; `existsActiveByPet`.

---

## Suggested fix order (when you tackle matching)

| Priority | Item | Why first |
|----------|------|-----------|
| P0 | Soft-delete ends matches / cleans requests (#11) | Breaks matching correctness |
| P1 | Don’t show rejected-recently (#4) | Big UX win, small logic |
| P1 | Hard max distance filter (#2) | Stops irrelevant far pets |
| P1 | Re-validate `active` when hydrating cached feed IDs (#5) | Stops dead profiles in UI |
| P2 | Evict feeds on profile deactivate / block / location change (#5–6) | Fresher discovery |
| P2 | Breed normalization or aliases (#3) | Fairer same-breed boost |
| P2 | Ignore `(0,0)` in proximity score (#8) | Cleaner nearby ranking |
| P3 | Preferences, bio in feed, richer score (#1, #9, #10, #13) | Differentiation |
| P3 | SQL limit / geo prefilter (#7) | Scale |

---

## Bottom line

The matcher is **clear and shippable**, but weak on **personalization**, **reject memory**, **cache freshness**, **distance hard limits**, and **deletion/match cleanup**. Fix correctness (#11) before investing in smarter ranking.
