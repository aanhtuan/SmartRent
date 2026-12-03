package com.smartrent.payment.application;

import com.smartrent.contract.application.ContractAccess;
import com.smartrent.identity.application.Actor;
import com.smartrent.media.application.MediaStorageService;
import com.smartrent.shared.api.ApiFailure;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.Instant;
import java.util.Comparator;
import java.util.Set;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Invoice-scoped receiving instructions with locally generated VietQR; never records payment. */
@Service
@Profile("!foundation-test")
public class InvoicePaymentQrService {
  private static final Set<String> NAMES = Set.of("payment-qr.png", "payment-qr.jpg");
  private final InvoiceService invoices;
  private final ContractAccess contracts;
  private final MediaStorageService media;

  public InvoicePaymentQrService(
      InvoiceService invoices, ContractAccess contracts, MediaStorageService media) {
    this.invoices = invoices;
    this.contracts = contracts;
    this.media = media;
  }

  public record Qr(UUID id, String fileName, Instant createdAt) {}
  public record TransferQr(String imageDataUrl, long amount, String reference, long invoiceRevision) {}
  public record View(Qr qr, String status, TransferQr transferQr) {}

  @Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
  public View view(Actor actor, UUID invoiceId) {
    var invoice = invoices.view(invoiceId, actor);
    UUID owner = contracts.owner((UUID) invoice.get("contract_id"));
    // A tenant's attachment, even with a matching filename, cannot become the receiving QR.
    var qr = media.listByTarget("INVOICE", invoiceId, actor).stream()
        .filter(file -> owner.equals(file.uploaderUserId) && NAMES.contains(file.fileName))
        .max(Comparator.comparing((com.smartrent.media.domain.MediaFile file) -> file.createdAt)
            .thenComparing(file -> file.id))
        .map(file -> new Qr(file.id, "Mã QR nhận tiền của chủ trọ", file.createdAt))
        .orElse(null);
    if (qr == null) return new View(null, "NONE", null);
    long amount = ((Number) invoice.get("outstanding")).longValue();
    if (!"ISSUED".equals(invoice.get("issue_state")) || amount <= 0) {
      return new View(qr, "NOT_PAYABLE", null);
    }
    byte[] original = media.getFileContent(qr.id(), actor);
    try {
      String payload = InvoiceQrCodec.transfer(
          InvoiceQrCodec.decode(original), amount, invoiceId);
      return new View(qr, "READY", new TransferQr(InvoiceQrCodec.image(payload), amount,
          InvoiceQrCodec.reference(invoiceId), ((Number) invoice.get("revision")).longValue()));
    } catch (Exception unsupported) {
      // Unreadable/non-NAPAS images retain the original manual instructions; no guessing.
      return new View(qr, "MANUAL", null);
    }
  }

  @Transactional(isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
  public View upload(Actor actor, UUID invoiceId, String contentType, byte[] bytes) {
    actor.requireLandlord();
    invoices.view(invoiceId, actor);
    if (!Set.of("image/png", "image/jpeg").contains(contentType == null ? "" : contentType)
        || bytes == null || bytes.length == 0 || bytes.length > 2 * 1024 * 1024) {
      throw new ApiFailure(400, "INVALID_PAYMENT_QR", "Chọn ảnh PNG hoặc JPG, tối đa 2 MB.");
    }
    try (var input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
      var readers = ImageIO.getImageReaders(input);
      if (!readers.hasNext()) throw ApiFailure.invalid();
      var reader = readers.next();
      try {
        reader.setInput(input);
        int width = reader.getWidth(0), height = reader.getHeight(0);
        String format = reader.getFormatName();
        if (width < 128 || height < 128 || width > 4096 || height > 4096
            || !("png".equalsIgnoreCase(format) || "jpeg".equalsIgnoreCase(format))) {
          throw ApiFailure.invalid();
        }
      } finally {
        reader.dispose();
      }
    } catch (IOException failure) {
      throw ApiFailure.invalid();
    }
    media.store(actor, "INVOICE", invoiceId,
        "image/png".equals(contentType) ? "payment-qr.png" : "payment-qr.jpg", contentType, bytes);
    return view(actor, invoiceId);
  }
}
