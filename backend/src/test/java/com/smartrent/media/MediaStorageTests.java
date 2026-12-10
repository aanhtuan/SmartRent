package com.smartrent.media;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.smartrent.identity.application.Actor;
import com.smartrent.identity.domain.AccountRole;
import com.smartrent.media.application.MediaStorageService;
import com.smartrent.media.application.MediaAccess;
import com.smartrent.media.domain.*;
import com.smartrent.shared.api.ApiFailure;
import java.io.IOException;
import java.nio.file.*;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MediaStorageTests {
  private MediaRepository repo;
  private MediaStorageService service;
  private MediaAccess access;
  private Path tempDir;
  private final Actor tenant = new Actor(UUID.randomUUID(), AccountRole.TENANT);

  @BeforeEach
  void setUp() throws IOException {
    repo = mock(MediaRepository.class);
    tempDir = Files.createTempDirectory("smartrent-media-test");
    access = mock(MediaAccess.class);
    when(access.visible(any(), any())).thenReturn(true);
    service = new MediaStorageService(repo, access, tempDir.toString());
  }

  @AfterEach
  void tearDown() throws IOException {
    try (var stream = Files.walk(tempDir)) {
      stream.sorted((a, b) -> b.compareTo(a)).forEach(p -> {
        try {
          Files.deleteIfExists(p);
        } catch (IOException ignored) {}
      });
    }
  }

  @Test
  void store_savesValidImage() {
    when(repo.save(any())).thenAnswer(inv -> inv.getArgument(0));

    byte[] content = "fake-image-bytes".getBytes();
    var file =
        service.store(
            tenant,
            "MAINTENANCE",
            UUID.randomUUID(),
            "photo.jpg",
            "image/jpeg",
            content);

    assertNotNull(file);
    assertEquals("MAINTENANCE", file.targetType);
    assertEquals("photo.jpg", file.fileName);
    assertEquals("image/jpeg", file.mimeType);
    assertFalse(Paths.get(file.filePath).isAbsolute());
    assertEquals(1, Paths.get(file.filePath).getNameCount());
    assertTrue(Files.exists(tempDir.resolve(file.filePath)));
  }

  private MediaFile metadata(String path) {
    var file = new MediaFile();
    file.id = UUID.randomUUID();
    file.uploaderUserId = tenant.id();
    file.targetType = "INVOICE";
    file.targetId = UUID.randomUUID();
    file.filePath = path;
    when(repo.find(file.id)).thenReturn(file);
    when(repo.lock(file.id)).thenReturn(file);
    return file;
  }

  @Test
  void read_usesCurrentUploadRootForRelativeAndLegacyAbsolutePaths() throws IOException {
    String name = UUID.randomUUID() + ".png";
    byte[] content = "original-qr-image".getBytes();
    Files.write(tempDir.resolve(name), content);
    for (String path : new String[] {name, tempDir.resolve(name).toString(), "/previous-host/uploads/" + name}) {
      var file = metadata(path);
      assertArrayEquals(content, service.getFileContent(file.id, tenant));
      assertEquals(path, file.filePath, "Reading must not rewrite retained metadata");
    }
    verify(repo, never()).save(any());
  }

  @Test
  void delete_usesCurrentUploadRootForRelocatedLegacyMedia() throws IOException {
    String name = UUID.randomUUID() + ".jpg";
    Files.write(tempDir.resolve(name), "original-image".getBytes());
    var file = metadata("/previous-host/uploads/" + name);
    service.delete(file.id, tenant);
    assertFalse(Files.exists(tempDir.resolve(name)));
    verify(repo).delete(file.id);
  }

  @Test
  void read_rejectsMissingFilesAndInvalidStorageKeys() throws IOException {
    String name = UUID.randomUUID() + ".png";
    Files.write(tempDir.resolve(name), "inside-image".getBytes());
    for (String path : new String[] {UUID.randomUUID() + ".png", "../" + name,
        "/previous-host/uploads/../" + name, "nested/" + name, "/etc/passwd"}) {
      var file = metadata(path);
      assertEquals(404, assertThrows(ApiFailure.class,
          () -> service.getFileContent(file.id, tenant)).status());
    }
  }

  @Test
  void readAndDelete_rejectSymbolicLinks() throws IOException {
    Path original = tempDir.resolve("private-file.txt");
    Files.writeString(original, "not-an-upload");
    String name = UUID.randomUUID() + ".png";
    Files.createSymbolicLink(tempDir.resolve(name), original);
    var file = metadata(name);
    assertEquals(404, assertThrows(ApiFailure.class,
        () -> service.getFileContent(file.id, tenant)).status());
    assertEquals(404, assertThrows(ApiFailure.class,
        () -> service.delete(file.id, tenant)).status());
    assertEquals("not-an-upload", Files.readString(original));
    verify(repo, never()).delete(any());
  }

  @Test
  void readAndDelete_authorizeBeforeAccessingRelocatedMedia() throws IOException {
    String name = UUID.randomUUID() + ".png";
    Path original = tempDir.resolve(name);
    Files.writeString(original, "original-image");
    var file = metadata("/previous-host/uploads/" + name);
    doThrow(ApiFailure.missing()).when(access).target(any(), any(), any(), anyBoolean());
    assertEquals(404, assertThrows(ApiFailure.class,
        () -> service.getFileContent(file.id, tenant)).status());
    assertEquals(404, assertThrows(ApiFailure.class,
        () -> service.delete(file.id, tenant)).status());
    assertTrue(Files.exists(original));
    verify(repo, never()).delete(any());
  }

  @Test
  void store_rejectsExecutableFile() {
    byte[] content = "malicious".getBytes();
    assertThrows(
        ApiFailure.class,
        () ->
            service.store(
                tenant,
                "MAINTENANCE",
                UUID.randomUUID(),
                "script.exe",
                "application/x-msdownload",
                content));
  }

  @Test
  void store_rejectsInvalidTargetType() {
    byte[] content = "fake-image".getBytes();
    assertThrows(
        ApiFailure.class,
        () ->
            service.store(
                tenant,
                "UNKNOWN_TARGET",
                UUID.randomUUID(),
                "photo.png",
                "image/png",
                content));
  }
}
