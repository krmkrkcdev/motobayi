package com.motobayi.service.domain;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ImageFormatTest {

    @Test
    void detectsFormatFromFirstBytesNotFromName() {
        assertThat(ImageFormat.detect(new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0})).isEqualTo(ImageFormat.JPEG);
        assertThat(ImageFormat.detect(new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0})).isEqualTo(ImageFormat.PNG);
        assertThat(ImageFormat.detect("RIFF\0\0\0\0WEBPVP8 ".getBytes(StandardCharsets.ISO_8859_1))).isEqualTo(ImageFormat.WEBP);
    }

    @Test
    void rejectsNonImagesEmptyAndOversized() {
        assertThatThrownBy(() -> ImageFormat.detect("<html><script>".getBytes(StandardCharsets.UTF_8)))
                .extracting("code").isEqualTo("photo.unsupported-format");
        assertThatThrownBy(() -> ImageFormat.detect(new byte[0])).extracting("code").isEqualTo("photo.empty");
        byte[] big = new byte[ImageFormat.MAX_BYTES + 1];
        big[0] = (byte) 0xFF; big[1] = (byte) 0xD8; big[2] = (byte) 0xFF;
        assertThatThrownBy(() -> ImageFormat.detect(big)).extracting("code").isEqualTo("photo.too-large");
    }
}
