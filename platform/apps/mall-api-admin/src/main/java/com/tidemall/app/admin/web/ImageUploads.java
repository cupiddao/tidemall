package com.tidemall.app.admin.web;

import com.tidemall.common.core.BizException;
import com.tidemall.common.core.CommonErrorCode;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Set;

/** 后台图片上传的统一类型/大小/文件头校验。 */
final class ImageUploads {

    static final Set<String> TYPES = Set.of("image/png", "image/jpeg", "image/webp", "image/gif");

    private ImageUploads() {
    }

    static byte[] requireImage(MultipartFile file, long maxBytes) throws IOException {
        String contentType = file.getContentType();
        if (contentType == null || !TYPES.contains(contentType.toLowerCase())) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED,
                    "仅支持 PNG/JPEG/WebP/GIF 图片");
        }
        if (file.getSize() > maxBytes) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "图片大小超出限制");
        }
        byte[] bytes = file.getBytes();
        if (!looksLikeImage(bytes)) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "图片文件内容不合法");
        }
        return bytes;
    }

    private static boolean looksLikeImage(byte[] data) {
        if (data == null || data.length < 12) {
            return false;
        }
        if ((data[0] & 0xFF) == 0x89 && data[1] == 'P' && data[2] == 'N' && data[3] == 'G') {
            return true;
        }
        if ((data[0] & 0xFF) == 0xFF && (data[1] & 0xFF) == 0xD8 && (data[2] & 0xFF) == 0xFF) {
            return true;
        }
        if (data[0] == 'G' && data[1] == 'I' && data[2] == 'F' && data[3] == '8') {
            return true;
        }
        return data[0] == 'R' && data[1] == 'I' && data[2] == 'F' && data[3] == 'F'
                && data[8] == 'W' && data[9] == 'E' && data[10] == 'B' && data[11] == 'P';
    }
}
