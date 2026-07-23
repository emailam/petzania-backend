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
**Text ranking:** `pets.description` (partner bio removed with profiles).

---

## User flow (after)

1. Create pet → if single, it can browse feed and appear for others  
2. Send request → accept → matched  
3. End match → single again → back in feed automatically  

No opt-in / deactivate step. Matched pet cannot browse or request until match ends.

---

## Done when

- [x] Single pet can open feed without profile API  
- [x] Single pet appears in others’ feeds (same rules as today minus profile)  
- [x] Matched pet excluded from feed and cannot send requests / browse  
- [x] Profile activate/deactivate endpoints removed  
- [x] `pet_partner_profiles` dropped (V44); ranking uses `pets.description`  
- [x] Tests green  
