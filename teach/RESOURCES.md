# Cloud / Media Resources

## Knowledge

- Source of truth: [`MediaService.java`](../fauna/src/main/java/com/example/fauna/cloud/service/impl/MediaService.java)
  Validation, purpose rules, URL resolve, attach assert, cleanup. Prefer this over any summary.
- Source of truth: [`CloudService.java`](../fauna/src/main/java/com/example/fauna/cloud/service/impl/CloudService.java) and [`NoopCloudService.java`](../fauna/src/main/java/com/example/fauna/cloud/service/noop/NoopCloudService.java)
  Upload/delete I/O (S3 vs dev noop). Use for: key shape, size limits, profile split.
- API entry: [`CloudController.java`](../fauna/src/main/java/com/example/fauna/cloud/controller/CloudController.java)
  Multipart upload + delete endpoints.
- Tests: [`MediaServiceAttachTest.java`](../fauna/src/test/java/com/example/fauna/cloud/service/impl/MediaServiceAttachTest.java), [`MediaServiceTest.java`](../fauna/src/test/java/com/example/fauna/cloud/service/impl/MediaServiceTest.java), [`CloudControllerIntegrationTests.java`](../fauna/src/test/java/com/example/fauna/cloud/controller/CloudControllerIntegrationTests.java)
  Executable contracts for validation and attach. Use for: “is this intentional?”
- [AWS: Creating object key names](https://docs.aws.amazon.com/AmazonS3/latest/userguide/object-keys.html)
  Official rules for S3 keys. Use for: why keys look like `image/{uuid}-{name}`.
- [AWS: Optimizing Amazon S3 performance](https://docs.aws.amazon.com/AmazonS3/latest/userguide/optimizing-performance.html)
  Prefix / request-rate mental model. Use for: whether `image/` / `video/` / `doc/` prefixes matter at MVP scale.
- [Spring: Multipart file uploads](https://docs.spring.io/spring-framework/reference/web/webmvc/mvc-controller/ann-methods/multipart.html)
  Official multipart handling. Use for: `@RequestPart` upload path.

## Wisdom (Communities)

- Prefer asking the agent / teammate with a failing test over generic forums — purpose rules are product-specific.
- [AWS re:Post](https://repost.aws/) — high-signal for S3/CDN weirdness if you hit real AWS errors.

## Gaps

- No in-repo lifecycle job for orphan media; learn current behavior from `cleanupRemovedMedia` + `deleteFiles` only.
- MessageService track resources retired from this file when mission shifted to cloud (lessons 0001–0004 still exist under `lessons/`).
