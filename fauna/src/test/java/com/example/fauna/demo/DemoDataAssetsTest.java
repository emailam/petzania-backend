package com.example.fauna.demo;

import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.io.ClassPathResource;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class DemoDataAssetsTest {

    private static final List<FolderExpectation> EXPECTED_FOLDERS = List.of(
            new FolderExpectation("demo-data/images/users", 40),
            new FolderExpectation("demo-data/images/pets/cat", 40),
            new FolderExpectation("demo-data/images/pets/dog", 40));

    @Test
    void bundledPictures_areCompleteValidUniqueJpegsWithinConfiguredImageLimit() throws Exception {
        long configuredImageLimit = configuredImageLimit();
        Set<String> hashes = new HashSet<>();
        int totalFiles = 0;

        for (FolderExpectation expectation : EXPECTED_FOLDERS) {
            Path folder = new ClassPathResource(expectation.classpathFolder()).getFile().toPath();
            List<Path> files;
            try (var entries = Files.list(folder)) {
                files = entries.filter(Files::isRegularFile).sorted().toList();
            }

            assertThat(files)
                    .as("bundled images in %s", expectation.classpathFolder())
                    .hasSize(expectation.expectedCount())
                    .allMatch(path -> path.getFileName().toString().endsWith(".jpg"));

            for (Path file : files) {
                byte[] content = Files.readAllBytes(file);
                assertThat((long) content.length)
                        .as("size of %s", file.getFileName())
                        .isPositive()
                        .isLessThanOrEqualTo(configuredImageLimit);
                assertThat(content[0] & 0xff).as("JPEG start marker in %s", file.getFileName()).isEqualTo(0xff);
                assertThat(content[1] & 0xff).as("JPEG start marker in %s", file.getFileName()).isEqualTo(0xd8);
                assertThat(content[content.length - 2] & 0xff)
                        .as("JPEG end marker in %s", file.getFileName()).isEqualTo(0xff);
                assertThat(content[content.length - 1] & 0xff)
                        .as("JPEG end marker in %s", file.getFileName()).isEqualTo(0xd9);

                BufferedImage decoded = ImageIO.read(file.toFile());
                assertThat(decoded).as("decodable JPEG %s", file.getFileName()).isNotNull();
                assertThat(decoded.getWidth()).isPositive();
                assertThat(decoded.getHeight()).isPositive();

                assertThat(hashes.add(sha256(content)))
                        .as("unique image bytes for %s", file.getFileName())
                        .isTrue();
            }
            totalFiles += files.size();
        }

        assertThat(totalFiles).isEqualTo(120);
        assertThat(hashes).hasSize(120);
    }

    private long configuredImageLimit() throws IOException {
        var sources = new YamlPropertySourceLoader()
                .load("demo-asset-test", new ClassPathResource("application.yml"));
        Object configured = sources.getFirst().getProperty("spring.aws.max-size.image");
        assertThat(configured).as("spring.aws.max-size.image test configuration").isInstanceOf(Number.class);
        return ((Number) configured).longValue();
    }

    private String sha256(byte[] content) throws NoSuchAlgorithmException {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
    }

    private record FolderExpectation(String classpathFolder, int expectedCount) {
    }
}
