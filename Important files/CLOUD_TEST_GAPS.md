# Cloud module — agreed MVP test gaps

From grill session (see also `CONTEXT.md` language).

## Done

1. **Direct delete while referenced** — `CloudControllerIntegrationTests#deleteFiles_succeedsEvenWhenStillReferencedByProfile_knownDebt`
2. **Message soft-delete orphan** — `MessageControllerIntegrationTests#deleteFileMessage_leavesMediaRow_knownDebt`
3. **Soft-deleted Media on assert** — `CloudControllerIntegrationTests#assertMediaForPurpose_softDeletedMedia_throwsNotFound`
4. **Oversize upload (CloudService)** — `CloudServiceTest#uploadFiles_oversizeImage_throwsWithoutS3Put` (+ PDF variant)
5. **S3 putObject failure** — `CloudServiceUploadRollbackIntegrationTest#uploadFiles_s3PutFails_rollsBackMediaRow`

## Deferred

- Pet parallel lists: switch `resolveUrls` → `resolveUrlMap` (see `IMPORTANT_THINGS_TO_FIX.md`).
