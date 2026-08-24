# Demo image sources

These files are bundled only to make local and staging demo data visually complete. They are not production branding assets.

## User portraits

The 40 files in `users/` were downloaded on 2026-08-24 from the public Random User portrait collection:

`https://randomuser.me/api/portraits/{men|women}/{id}.jpg`

The filenames map to the fixed demo usernames. Male portrait IDs are 1-16 and 18-21; female portrait IDs are 1-20. `baselreda.jpg` uses male ID 21 because ID 17 duplicated another published portrait.

Source and usage information: https://randomuser.me/photos and https://randomuser.me/copyright

## Pet pictures

- Files in `pets/cat/` were downloaded on 2026-08-24 from Cat as a Service: https://cataas.com/
- Files in `pets/dog/` were downloaded on 2026-08-24 from PlaceDog IDs 1-40: https://placedog.net/images

Every public image is copied into the configured application bucket during seeding. The running application never depends on these websites.

## Integrity

The automated demo asset test enforces:

- exactly 40 user, 40 cat, and 40 dog files;
- valid JPEG content;
- no empty or oversized file;
- no duplicate SHA-256 content hash.

