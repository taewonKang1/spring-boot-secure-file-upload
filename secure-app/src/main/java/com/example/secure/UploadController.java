package com.example.secure;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** [보안 적용] 자료실 컨트롤러. 검증과 저장은 FileStorageService 에 맡긴다. */
@Controller
public class UploadController {

    private final FileStorageService storage;

    public UploadController(FileStorageService storage) {
        this.storage = storage;
    }

    @GetMapping("/")
    public String index(Model model) {
        model.addAttribute("files", storage.list());
        return "index";
    }

    /** 검증에 실패하면 InvalidFileException 이 발생하고 UploadExceptionHandler 가 400 으로 응답한다. */
    @PostMapping("/upload")
    public String upload(@RequestParam("file") MultipartFile file, RedirectAttributes redirect)
            throws IOException {
        StoredFile stored = storage.store(file);
        redirect.addFlashAttribute("message", "업로드 완료: " + stored.originalName());
        return "redirect:/";
    }

    /**
     * 방어 6: 업로드 파일은 이 메서드로만 내려준다.
     * 파일을 바이트 그대로 스트리밍할 뿐 JSP 엔진을 거치지 않으므로, 어떤 파일도 서버에서 실행되지 않는다.
     */
    @GetMapping("/files/{id}")
    public ResponseEntity<Resource> download(@PathVariable UUID id) {
        StoredFile file = storage.find(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));

        // 이미지는 화면에 표시(inline), 그 밖의 파일은 항상 내려받기(attachment)로 응답한다.
        ContentDisposition disposition = (file.isImage() ? ContentDisposition.inline() : ContentDisposition.attachment())
                .filename(file.originalName(), StandardCharsets.UTF_8)
                .build();

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.contentType()))   // 서버가 확정한 타입
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")                  // 브라우저의 타입 추측 금지
                .body(new FileSystemResource(storage.pathOf(file)));
    }
}
