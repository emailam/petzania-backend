# Message Encryption — Simple Explanation

## What changed?

We added automatic encryption to `Message.content`.

```text
Client sends:       Hello!
Application sees:   Hello!
Database stores:    enc:v1:...encrypted text...
Client receives:    Hello!
```

The frontend, controller, service, DTO, and repository still use normal text.

## The complete flow

### When saving

1. JPA gives the message text to `MessageContentConverter`.
2. The converter uses Spring Security to encrypt it.
3. PostgreSQL stores the encrypted result.

### When reading

1. JPA reads the encrypted result from PostgreSQL.
2. The converter uses Spring Security to decrypt it.
3. The application receives the original text.

## Production code changes

### `MessageContentConverter.java`

This is the only encryption class.

- Spring's `Encryptors.delux()` performs AES-256-GCM encryption and decryption.
- `enc:v1:` identifies encrypted values.
- Values without the prefix are treated as old plaintext messages.
- `null` remains `null` for file-only messages.

### `Message.java`

```java
@Convert(converter = MessageContentConverter.class)
@ToString.Exclude
```

- `@Convert` makes encryption and decryption automatic.
- `@ToString.Exclude` prevents message text from appearing in the entity's generated log text.

### `application.yml`

```yaml
fauna:
  chat:
    message-encryption-key: ${MESSAGE_ENCRYPTION_KEY}
```

The key comes from the environment and is not stored in source code.

## Test changes

The focused tests verify that:

- PostgreSQL stores encrypted text.
- APIs and chat previews return normal text.
- Encrypting the same message twice produces different results.
- Modified ciphertext cannot be decrypted.
- Old plaintext and `null` remain readable.
- A blank key is rejected.

The test environment uses a fake test-only key, never the real key.

## What did not change?

- No API changes.
- No frontend changes.
- No service or repository changes.
- No database migration.
- Media files are unaffected.

## Important

1. Replace the local placeholder with a strong random key before production.
2. Every application instance must use the same key.
3. Do not lose or replace the key, or encrypted messages will become unreadable.
4. This is database encryption, not end-to-end encryption; the backend can decrypt messages.

## In one sentence

One JPA converter automatically encrypts messages before saving and decrypts them after reading.
