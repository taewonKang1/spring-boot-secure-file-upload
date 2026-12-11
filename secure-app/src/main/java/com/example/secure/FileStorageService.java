package com.example.secure;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import org.apache.tika.Tika;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * [보안 적용] 업로드 파일을 검증하고 저장하는 서비스.
 *
 * 한 가지 검사에 기대지 않고 여러 겹으로 막는다(심층 방어).
 *   방어 1. 확장자 화이트리스트: 허용 목록에 있는 확장자만 받는다.
 *   방어 2. 내용 검증: Content-Type 헤더를 믿지 않고 파일 내용(매직 바이트)으로 형식을 판별한다.
 *   방어 3. 이미지 재인코딩: 이미지를 디코딩한 뒤 새로 인코딩해 숨겨 넣은 코드를 제거한다.
 *   방어 4. 서버가 만든 무작위 파일명: 원본 파일명은 저장 경로에 쓰지 않는다.
 *   방어 5. 웹 루트 밖 저장: URL 로 직접 접근하거나 JSP 엔진이 실행할 수 없는 위치에 둔다.
 */
@Service
public class FileStorageService {

    /** 방어 1: 허용 확장자와, 그 확장자에 기대하는 MIME 타입 */
    private static final Map<String, String> ALLOWED_TYPES = Map.of(
            "png", "image/png",
            "jpg", "image/jpeg",
            "jpeg", "image/jpeg",
            "gif", "image/gif",
            "pdf", "application/pdf");

    /** 파일명에 허용하는 문자: 글자(한글 포함), 숫자, 공백, 마침표, 밑줄, 괄호, 하이픈 */
    private static final String SAFE_NAME_PATTERN = "[\\p{L}\\p{N} ._()\\-]+";
    private static final int MAX_NAME_LENGTH = 100;

    /** 압축 폭탄(작은 파일이 거대한 비트맵으로 풀리는 이미지) 방지용 화소 수 상한 */
    private static final long MAX_IMAGE_PIXELS = 20_000_000L;   // 예: 5000 x 4000

    private final Path storageRoot;
    private final Tika tika = new Tika();
    private final List<StoredFile> files = new CopyOnWriteArrayList<>();

    /** 방어 5: 저장 위치는 설정(app.upload.dir)으로 받으며, 웹 루트(src/main/webapp) 밖이어야 한다. */
    public FileStorageService(@Value("${app.upload.dir}") String uploadDir) throws IOException {
        this.storageRoot = Path.of(uploadDir).toAbsolutePath().normalize();
        Files.createDirectories(storageRoot);
        ImageIO.setUseCache(false);
    }

    public StoredFile store(MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new InvalidFileException("빈 파일은 업로드할 수 없습니다.");
        }

        // 방어 1: 파일명 정리 후 확장자 화이트리스트 검사
        String originalName = cleanFilename(file.getOriginalFilename());
        String extension = extensionOf(originalName);
        String expectedType = ALLOWED_TYPES.get(extension);
        if (expectedType == null) {
            throw new InvalidFileException("허용되지 않는 확장자입니다: " + extension);
        }

        // 방어 2: 파일 앞부분의 매직 바이트로 실제 형식을 판별한다.
        //         file.getContentType() 은 공격자가 마음대로 보낼 수 있는 값이므로 쓰지 않는다.
        String detectedType;
        try (InputStream in = file.getInputStream()) {
            detectedType = tika.detect(in);
        }
        if (!expectedType.equals(detectedType)) {
            throw new InvalidFileException("파일 내용이 확장자(" + extension + ")와 일치하지 않습니다.");
        }

        // 방어 4: 저장 파일명은 서버가 만든 UUID + 검증된 확장자
        UUID id = UUID.randomUUID();
        String storedName = id + "." + extension;

        // 방어 5: 웹 루트 밖 저장소 아래인지 한 번 더 확인 (경로 조작 방지)
        Path target = storageRoot.resolve(storedName).normalize();
        if (!target.startsWith(storageRoot)) {
            throw new InvalidFileException("잘못된 저장 경로입니다.");
        }

        if (expectedType.startsWith("image/")) {
            // 방어 3: 이미지는 원본 바이트를 그대로 두지 않고 다시 인코딩해 저장
            reencodeImage(file, extension, target);
        } else {
            try (InputStream in = file.getInputStream()) {
                Files.copy(in, target);
            }
        }

        StoredFile stored = new StoredFile(id, originalName, storedName, expectedType, Files.size(target));
        files.add(stored);
        return stored;
    }

    public List<StoredFile> list() {
        return List.copyOf(files);
    }

    public Optional<StoredFile> find(UUID id) {
        return files.stream().filter(f -> f.id().equals(id)).findFirst();
    }

    public Path pathOf(StoredFile file) {
        return storageRoot.resolve(file.storedName());
    }

    /**
     * 클라이언트가 보낸 파일명에서 경로를 떼어 내고, 허용 문자 밖의 글자가 있으면 거부한다.
     * 이 값은 화면 표시와 다운로드 이름에만 쓰이고 저장 경로에는 쓰이지 않는다.
     */
    private String cleanFilename(String submitted) {
        if (submitted == null || submitted.isBlank()) {
            throw new InvalidFileException("파일명이 없습니다.");
        }
        // "C:\dir\a.png", "../../a.png" 처럼 경로가 붙어 오면 마지막 요소만 남긴다.
        String name = submitted.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1).trim();

        if (name.isEmpty() || name.length() > MAX_NAME_LENGTH) {
            throw new InvalidFileException("파일명 길이가 올바르지 않습니다.");
        }
        // 널 바이트, 콜론(shell.jsp::$DATA), 세미콜론, % 등은 여기서 모두 걸러진다.
        if (!name.matches(SAFE_NAME_PATTERN) || name.startsWith(".")) {
            throw new InvalidFileException("파일명에 허용되지 않는 문자가 있습니다.");
        }
        return name;
    }

    /** 마지막 마침표 뒤를 소문자로 돌려준다. "a.JSP" -> "jsp", "a.jsp." -> "" */
    private String extensionOf(String name) {
        int dot = name.lastIndexOf('.');
        return (dot < 0) ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    /** 방어 3: 이미지를 디코딩해 화소 데이터만 꺼낸 뒤 같은 형식으로 다시 인코딩한다. */
    private void reencodeImage(MultipartFile file, String extension, Path target) throws IOException {
        BufferedImage image;
        try (InputStream in = file.getInputStream();
                ImageInputStream imageIn = ImageIO.createImageInputStream(in)) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(imageIn);
            if (!readers.hasNext()) {
                throw new InvalidFileException("이미지로 해석할 수 없는 파일입니다.");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(imageIn);
                long pixels = (long) reader.getWidth(0) * reader.getHeight(0);
                if (pixels > MAX_IMAGE_PIXELS) {
                    throw new InvalidFileException("이미지 해상도가 너무 큽니다.");
                }
                image = reader.read(0);
            } finally {
                reader.dispose();
            }
        } catch (InvalidFileException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            throw new InvalidFileException("손상되었거나 이미지가 아닌 파일입니다.");
        }

        String format = extension.equals("jpeg") ? "jpg" : extension;
        if (!ImageIO.write(image, format, target.toFile())) {
            Files.deleteIfExists(target);
            throw new InvalidFileException("지원하지 않는 이미지 형식입니다.");
        }
    }
}
