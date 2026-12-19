package com.motobayi.service.domain;

import com.motobayi.shared.domain.DomainException;

/**
 * Yüklenen dosyanın gerçekten resim olduğunu ilk baytlarından ("magic number") anlar. Tarayıcının gönderdiği
 * Content-Type ya da dosya uzantısı kullanıcı kontrolündedir; onlara güvenilmez.
 */
public enum ImageFormat {
    JPEG("image/jpeg", "jpg"),
    PNG("image/png", "png"),
    WEBP("image/webp", "webp");

    public static final int MAX_BYTES = 10 * 1024 * 1024;
    public static final int MAX_PER_WORK_ORDER = 20;

    private final String contentType;
    private final String extension;

    ImageFormat(String contentType, String extension) {
        this.contentType = contentType;
        this.extension = extension;
    }

    public static ImageFormat detect(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            throw new DomainException("photo.empty", "Dosya boş");
        }
        if (bytes.length > MAX_BYTES) {
            throw new DomainException("photo.too-large", "Fotoğraf en fazla 10 MB olabilir");
        }
        if (startsWith(bytes, 0, 0xFF, 0xD8, 0xFF)) {
            return JPEG;
        }
        if (startsWith(bytes, 0, 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A)) {
            return PNG;
        }
        if (startsWith(bytes, 0, 'R', 'I', 'F', 'F') && startsWith(bytes, 8, 'W', 'E', 'B', 'P')) {
            return WEBP;
        }
        throw new DomainException("photo.unsupported-format", "Yalnızca JPEG, PNG ya da WebP yüklenebilir");
    }

    private static boolean startsWith(byte[] bytes, int offset, int... signature) {
        if (bytes.length < offset + signature.length) {
            return false;
        }
        for (int i = 0; i < signature.length; i++) {
            if ((bytes[offset + i] & 0xFF) != signature[i]) {
                return false;
            }
        }
        return true;
    }

    public String contentType() {
        return contentType;
    }

    public String extension() {
        return extension;
    }
}
