# Mission: Own the cloud/media module before MVP

## Why
Petzania stores profile pics, pet gallery, vaccine docs, and chat attachments through the cloud module. You need to own upload → attach → resolve → delete deeply enough that you can explain every trust boundary, predict failure modes, and not ship broken media references.

## Success looks like
- Explain the split: `CloudController` → `ICloudService` (`CloudService` / `NoopCloudService`) vs `MediaService`
- Trace upload → DB row → S3/noop key → CDN URL → attach via `assertMediaForPurpose`
- Name every `MediaPurpose`, allowed types, and max attach counts
- Predict what happens on delete, replace (`cleanupRemovedMedia`), and soft-delete (DB vs S3)
- Know which risks are tested vs still open for deploy

## Constraints
- Prefer short, hard lessons tied to this codebase (your preference)
- Concise explanations; many quizzes
- Teaching files stay under `teach/`

## Out of scope
- Rewriting storage to signed URLs / private buckets (unless you later expand the mission)
- Full AWS IAM deep-dive beyond what this module uses
- Building a virus scanner
