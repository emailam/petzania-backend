# Petzania media / cloud

Language for files that users upload and later attach to profiles, pets, chat, or vaccines.

## Language

**Media**:
A stored file record (and usually an object in cloud storage) identified by a media id, owned by one user, tagged with a purpose.
_Avoid_: Attachment (ambiguous with chat), asset, blob

**Purpose**:
The intended use declared at upload: profile picture, pet gallery, vaccine record, or chat attachment. Attach must use the same purpose.
_Avoid_: Type (means MIME), category, kind

**Upload**:
Creating Media from a multipart file. Does not by itself set profile/pet/chat fields.
_Avoid_: Attach, save to profile

**Attach**:
Linking an existing media id onto a domain entity after ownership/purpose checks.
_Avoid_: Upload, bind

**Direct delete**:
Removing Media via the cloud delete API (owner or admin). Today this does not check whether anything still references the media.
_Avoid_: Cleanup (different path)

**Cleanup**:
Deleting Media that dropped out of a replace set only when nothing still references it (profile, pet pictures/vaccines, messages).
_Avoid_: Direct delete, cascade

**Resolve**:
Turning a media id into a public CDN URL for clients.
_Avoid_: Download, fetch (implies streaming through the API)

## Flagged ambiguities

**Delete while referenced**:
Product currently allows direct delete even if Media is still attached. Test plan will lock that current behavior as known debt (not the desired long-term rule).

**Message delete vs Media**:
Soft-deleting a file chat message does not remove Media. Test plan will assert Media can remain (orphan debt), not require cleanup on message delete.

**Soft-deleted Media**:
After soft-delete, Media is invisible to normal lookups. Asserting attach on that id must fail as not found. MVP test pack includes this case.

**Resolve list alignment**:
Parallel media-id and URL lists must stay index-aligned. Dropping missing ids when resolving is deferred debt (`resolveUrlMap` later); not in the immediate MVP test pack.

**Size limit**:
Production upload rejects files over configured max bytes per kind (image / video / pdf). MVP test pack includes oversize rejects on the CloudService path.

**Upload atomicity**:
If cloud storage put fails after Media is written, the Media row must not remain. MVP test pack includes S3-failure rollback on CloudService.

## Example dialogue

Dev: “User uploaded a photo — is it their avatar?”  
Expert: “No. That’s only **upload**. **Attach** happens when they update the profile with that media id.”  
Dev: “If they **direct delete** that media while it’s still the avatar?”  
Expert: “Today it goes through. **Cleanup** on replace is the path that respects references.”
