# Partner Matching Simplification

**Goal:** Remove manual “activate partner profile.” A pet is in breeding **automatically when single**.

---

## Rule change

| | Today | After |
|--|--------|--------|
| In feed / can browse | Owner must `PUT /profile` with `active: true` | Pet has **no active match** + normal pet rules |
| “Single” | No match in `pet_matches` (`ended_at` null) | Same — this **is** the gate |

**Still required:** owner location (not `0,0`) for distance ranking.  
**Still excluded:** active match, pending request, block, species/gender rules, max distance.

---

## User flow (after)

1. Create pet → if single, it can browse feed and appear for others  
2. Send request → accept → matched  
3. End match → single again → back in feed automatically  

No opt-in / deactivate step.

---

## Backend changes

### 1. Feed SQL (`PetPartnerProfileRepository.findRankedCandidateIds`)
- Remove `JOIN pet_partner_profiles` + `pp.active = TRUE`
- Query **`pets`** (+ users) directly
- Keep: no active match, no pending request, block, species, gender, location, maxKm

### 2. Browse feed (`MatchmakingService.getFeed`)
- Remove “Activate a partner profile before browsing”
- Require: owned pet + **no active match** + owner location

### 3. Send request (`MatchmakingService.createRequest`)
- Remove `existsByPetIdAndActiveTrue` checks for both pets
- Keep: no active match on either pet

### 4. Feed response (`getFeed` hydrate)
- Stop loading `PetPartnerProfile` for candidate bio (or load bio from pet/profile only if you keep bio table)

### 5. API cleanup
- **Remove or deprecate:** `PUT /api/partner/profile`, `DELETE /api/partner/profile/{petId}`
- **Keep:** feed, requests, accept/reject/cancel, matches, end match

### 6. Partner profile table (`pet_partner_profiles`)
- **Option A (simplest):** stop using `active`; table optional for bio only later  
- **Option B:** drop table in a later migration after code no longer references it  

No migration required for MVP if you only change queries and stop calling profile APIs.

---

## Tests to update

- Remove/adjust tests that require profile activation before feed/request  
- Add: single pet can browse + appear without `upsertProfile`  
- Add: matched pet cannot browse or appear in feed  
- Keep: accept, block, distance, species/gender tests

---

## Done when

- [ ] Single pet can open feed without profile API  
- [ ] Single pet appears in others’ feeds (same rules as today minus profile)  
- [ ] Matched pet excluded from feed and cannot send requests  
- [ ] Profile activate/deactivate endpoints removed or deprecated  
- [ ] Tests green
