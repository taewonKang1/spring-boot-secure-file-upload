package com.example.secure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 보안 적용 버전의 업로드 방어가 실제로 동작하는지 확인하는 테스트.
 * 테스트용 저장소는 build/test-upload-storage 를 쓴다.
 */
@SpringBootTest(properties = "app.upload.dir=build/test-upload-storage")
@AutoConfigureMockMvc
class SecureUploadTests {

    /** 테스트용 JSP 본문. 해롭지 않은 표시 문자열만 출력하며, 업로드가 거부되는지 확인하는 데 쓴다. */
    private static final byte[] JSP_CODE =
            "<%@ page contentType=\"text/plain\" %><% out.print(\"JSP_CODE_MARKER\"); %>"
                    .getBytes(StandardCharsets.UTF_8);

    @Autowired
    MockMvc mvc;

    @Autowired
    FileStorageService storage;

    @Value("${app.upload.dir}")
    String uploadDir;

    @Test
    @DisplayName("jsp 확장자는 화이트리스트에서 거부된다")
    void rejectsJspExtension() throws Exception {
        mvc.perform(multipart("/upload").file(upload("webshell.jsp", "text/plain", JSP_CODE)))
                .andExpect(status().isBadRequest())
                .andExpect(model().attributeExists("error"));
    }

    @ParameterizedTest(name = "거부: {0}")
    @ValueSource(strings = {
            "SHELL.JSP", "shell.jspx", "shell.jsp.", "shell.jsp ", "shell.jsp::$DATA",
            "shell.jsp;.png", "shell.jsp%00.png", "shell.jsp\u0000.png", ".png", "shell"})
    @DisplayName("확장자 검사를 우회하려는 파일명은 모두 거부된다")
    void rejectsBypassNames(String filename) throws Exception {
        mvc.perform(multipart("/upload").file(upload(filename, "image/png", JSP_CODE)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("확장자와 Content-Type 을 png 로 속여도 내용 검사에서 거부된다")
    void rejectsWebshellDisguisedAsPng() throws Exception {
        mvc.perform(multipart("/upload").file(upload("shell.png", "image/png", JSP_CODE)))
                .andExpect(status().isBadRequest());
        mvc.perform(multipart("/upload").file(upload("shell.jsp.png", "image/png", JSP_CODE)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("PNG 시그니처만 앞에 붙인 가짜 이미지는 디코딩 단계에서 거부된다")
    void rejectsFakePngHeader() throws Exception {
        byte[] signature = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};
        mvc.perform(multipart("/upload").file(upload("fake.png", "image/png", concat(signature, JSP_CODE))))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("정상 PNG 는 UUID 이름으로 저장소 바로 아래에 저장되고, 원본 파일명의 경로는 버려진다")
    void storesValidPngUnderRandomName() throws Exception {
        mvc.perform(multipart("/upload").file(upload("../../evil.png", "image/png", png())))
                .andExpect(status().is3xxRedirection());

        StoredFile stored = lastStored();
        assertThat(stored.originalName()).isEqualTo("evil.png");
        assertThat(stored.storedName()).matches("[0-9a-f-]{36}\\.png");

        Path saved = storage.pathOf(stored);
        assertThat(saved).exists();
        assertThat(saved.getParent()).isEqualTo(Path.of(uploadDir).toAbsolutePath().normalize());
    }

    @Test
    @DisplayName("이미지 뒤에 덧붙인 JSP 코드는 재인코딩으로 제거된다")
    void stripsCodeAppendedToImage() throws Exception {
        mvc.perform(multipart("/upload").file(upload("photo.png", "image/png", concat(png(), JSP_CODE))))
                .andExpect(status().is3xxRedirection());

        String savedContent = new String(Files.readAllBytes(storage.pathOf(lastStored())), StandardCharsets.ISO_8859_1);
        assertThat(savedContent).doesNotContain("<%").doesNotContain("JSP_CODE_MARKER");
    }

    @Test
    @DisplayName("이미지 다운로드 응답에는 확정된 Content-Type, inline, nosniff 가 붙는다")
    void servesImageWithSafeHeaders() throws Exception {
        mvc.perform(multipart("/upload").file(upload("photo.png", "image/png", png())))
                .andExpect(status().is3xxRedirection());

        mvc.perform(get("/files/" + lastStored().id()))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/png"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.startsWith("inline")));
    }

    @Test
    @DisplayName("PDF 는 항상 attachment 로 내려준다")
    void servesPdfAsAttachment() throws Exception {
        byte[] pdf = "%PDF-1.4\n1 0 obj\n<< /Type /Catalog >>\nendobj\ntrailer\n<< /Root 1 0 R >>\n%%EOF\n"
                .getBytes(StandardCharsets.US_ASCII);
        mvc.perform(multipart("/upload").file(upload("report.pdf", "application/pdf", pdf)))
                .andExpect(status().is3xxRedirection());

        mvc.perform(get("/files/" + lastStored().id()))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf"))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.startsWith("attachment")));
    }

    @Test
    @DisplayName("없는 파일 ID 와 형식이 틀린 ID 는 404 / 400 으로 응답한다")
    void unknownIdIsNotServed() throws Exception {
        mvc.perform(get("/files/00000000-0000-0000-0000-000000000000")).andExpect(status().isNotFound());
        mvc.perform(get("/files/..%2f..%2fapplication.properties")).andExpect(status().is4xxClientError());
    }

    // ---- 도우미 메서드 ----

    private MockMultipartFile upload(String filename, String contentType, byte[] content) {
        return new MockMultipartFile("file", filename, contentType, content);
    }

    private StoredFile lastStored() {
        List<StoredFile> all = storage.list();
        return all.get(all.size() - 1);
    }

    private static byte[] png() throws IOException {
        BufferedImage image = new BufferedImage(32, 32, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return out.toByteArray();
    }

    private static byte[] concat(byte[] a, byte[] b) {
        byte[] joined = new byte[a.length + b.length];
        System.arraycopy(a, 0, joined, 0, a.length);
        System.arraycopy(b, 0, joined, a.length, b.length);
        return joined;
    }
}
