package com.smartrent.media.application;

import com.smartrent.identity.application.Actor;
import com.smartrent.media.domain.*;
import com.smartrent.shared.api.ApiFailure;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile("!foundation-test")
public class MediaStorageService {
  private final MediaRepository repo;
  private final MediaAccess access;
  private final Path storageDir;

  private static final Set<String> ALLOWED_MIME_TYPES =
      Set.of(
          "image/jpeg",
          "image/png",
          "image/webp",
          "image/gif",
          "video/mp4",
          "application/pdf");

  private static final long MAX_FILE_SIZE = 15 * 1024 * 1024; // 15 MB
  private static final java.util.regex.Pattern STORAGE_KEY = java.util.regex.Pattern.compile(
      "[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}\\.(jpg|png|webp|gif|mp4|pdf)");

  public MediaStorageService(
      MediaRepository repo,
      MediaAccess access,
      @Value("${SMARTRENT_UPLOAD_DIR:uploads}") String uploadPath) {
    this.repo = repo;
    this.access = access;
    this.storageDir = Paths.get(uploadPath).toAbsolutePath().normalize();
    try {
      Files.createDirectories(this.storageDir);
    } catch (IOException e) {
      throw new RuntimeException("Could not initialize storage directory", e);
    }
  }

  @Transactional
  public MediaFile store(
      Actor actor,
      String targetType,
      UUID targetId,
      String originalFilename,
      String contentType,
      byte[] bytes) {
    if (targetType == null || !Set.of("MAINTENANCE", "ROOM", "PROPERTY", "CONTRACT", "INVOICE").contains(targetType)) {
      throw ApiFailure.invalid();
    }
    if (bytes == null || bytes.length == 0 || bytes.length > MAX_FILE_SIZE) {
      throw ApiFailure.invalid();
    }
    if (contentType == null || !ALLOWED_MIME_TYPES.contains(contentType.toLowerCase())) {
      throw new ApiFailure(400, "INVALID_FILE_TYPE", "Only images, videos and PDFs are allowed.");
    }

    access.target(actor,targetType,targetId,true);
    if(actor.technician() && !contentType.toLowerCase(java.util.Locale.ROOT).startsWith("image/"))
      throw ApiFailure.invalid();
    String ext=switch(contentType.toLowerCase(java.util.Locale.ROOT)) {
      case "image/jpeg" -> ".jpg";case "image/png" -> ".png";case "image/webp" -> ".webp";
      case "image/gif" -> ".gif";case "video/mp4" -> ".mp4";default -> ".pdf";
    };

    String storedName = UUID.randomUUID() + ext;
    Path targetFile = storageDir.resolve(storedName).normalize();
    if(!targetFile.startsWith(storageDir))throw ApiFailure.invalid();

    try {
      Files.write(targetFile, bytes, StandardOpenOption.CREATE_NEW);
    } catch (IOException e) {
      throw new RuntimeException("Failed to store file on disk", e);
    }

    var mf = new MediaFile();
    mf.uploaderUserId = actor.id();
    mf.targetType = targetType;
    mf.targetId = targetId;
    mf.fileName = originalFilename != null ? originalFilename : storedName;
    mf.filePath = storedName;
    mf.mimeType = contentType;
    mf.fileSize = bytes.length;

    if(org.springframework.transaction.support.TransactionSynchronizationManager.isSynchronizationActive())
      org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(new org.springframework.transaction.support.TransactionSynchronization(){
        @Override public void afterCompletion(int status){if(status!=STATUS_COMMITTED)try{Files.deleteIfExists(targetFile);}catch(IOException ignored){}}
      });
    try{return repo.save(mf);}catch(RuntimeException failure){try{Files.deleteIfExists(targetFile);}catch(IOException ignored){}throw failure;}
  }

  @Transactional(readOnly = true)
  public MediaFile getMetadata(UUID id, Actor actor) {
    var mf = repo.find(id);
    if (mf == null) throw ApiFailure.missing();
    access.target(actor,mf.targetType,mf.targetId,false);
    if(!access.visible(actor,mf))throw ApiFailure.missing();
    return mf;
  }

  @Transactional(readOnly = true)
  public byte[] getFileContent(UUID id, Actor actor) {
    var mf = getMetadata(id,actor);
    try (var input = Files.newInputStream(storagePath(mf.filePath), LinkOption.NOFOLLOW_LINKS)) {
      return input.readAllBytes();
    } catch (IOException e) {
      throw ApiFailure.missing();
    }
  }

  /** Resolve legacy host paths by their generated blob key, only inside this upload root. */
  private Path storagePath(String storedPath) {
    try {
      Path original = Paths.get(storedPath);
      if (original.getFileName() == null || !original.equals(original.normalize())
          || !original.isAbsolute() && original.getNameCount() != 1) {
        throw ApiFailure.missing();
      }
      String key = original.getFileName().toString();
      if (!STORAGE_KEY.matcher(key).matches()) throw ApiFailure.missing();
      Path path = storageDir.resolve(key);
      if (Files.isSymbolicLink(path)) throw ApiFailure.missing();
      return path;
    } catch (InvalidPathException | NullPointerException failure) {
      throw ApiFailure.missing();
    }
  }

  @Transactional(readOnly = true)
  public List<MediaFile> listByTarget(String targetType, UUID targetId, Actor actor) {
    if (targetType == null || targetId == null) throw ApiFailure.invalid();
    access.target(actor,targetType,targetId,false);
    return repo.findByTarget(targetType, targetId).stream().filter(file -> access.visible(actor,file)).toList();
  }

  /** Locks files until the caller commits its report, preventing concurrent evidence deletion. */
  @Transactional
  public void repairEvidence(Actor actor, UUID request, java.util.List<UUID> ids) {
    for (UUID id : ids.stream().sorted().toList()) {
      var file = repo.lock(id);
      if(file == null || !"MAINTENANCE".equals(file.targetType) || !request.equals(file.targetId)
          || !actor.id().equals(file.uploaderUserId) || !file.mimeType.startsWith("image/")) throw ApiFailure.missing();
      access.target(actor,"MAINTENANCE",request,false);
    }
  }

  @Transactional
  public void delete(UUID id, Actor actor) {
    if(actor.technician())throw new ApiFailure(403,"FORBIDDEN","Submitted evidence cannot be deleted.");
    var mf = repo.lock(id);
    if(mf==null)throw ApiFailure.missing();
    access.target(actor,mf.targetType,mf.targetId,true);
    access.deletable(id);
    if (!mf.uploaderUserId.equals(actor.id()) && !actor.landlord()) {
      throw new ApiFailure(403, "FORBIDDEN", "Access denied.");
    }
    Path path = storagePath(mf.filePath);
    try {
      Files.deleteIfExists(path);
    } catch (IOException ignored) {}
    repo.delete(id);
  }
}
