package com.smartrent.payment.application;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.smartrent.contract.application.ContractAccess;
import com.smartrent.identity.application.Actor;
import com.smartrent.media.application.MediaStorageService;
import com.smartrent.media.domain.MediaFile;
import com.smartrent.shared.api.ApiFailure;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;

class InvoicePaymentQrServiceTests {
  final InvoiceService invoices = mock(InvoiceService.class);
  final ContractAccess contracts = mock(ContractAccess.class);
  final MediaStorageService media = mock(MediaStorageService.class);
  final InvoicePaymentQrService service = new InvoicePaymentQrService(invoices, contracts, media);
  final UUID id = UUID.randomUUID(), contract = UUID.randomUUID(), owner = UUID.randomUUID();
  final Actor actor = new Actor(owner, com.smartrent.identity.domain.AccountRole.LANDLORD);

  void ledger(String state, long amount, long revision) {
    when(invoices.view(id, actor)).thenReturn(Map.of("contract_id", contract, "outstanding", amount,
        "revision", revision, "issue_state", state));
    when(contracts.owner(contract)).thenReturn(owner);
  }
  MediaFile file(UUID uploader) {
    var file = new MediaFile(); file.id = UUID.randomUUID(); file.uploaderUserId = uploader;
    file.fileName = "payment-qr.png"; file.createdAt = Instant.now(); return file;
  }

  @Test void authorizationPrecedesReadingRecipientAndBytes() {
    when(invoices.view(id, actor)).thenThrow(ApiFailure.missing());
    assertThatThrownBy(() -> service.view(actor, id)).isInstanceOf(ApiFailure.class);
    verifyNoInteractions(contracts, media);
  }
  @Test void ignoresTenantLookalikeAndDoesNotDecodeUnpayableInvoices() {
    ledger("ISSUED", 1000, 1);
    when(media.listByTarget("INVOICE", id, actor)).thenReturn(List.of(file(UUID.randomUUID())));
    assertThat(service.view(actor, id).status()).isEqualTo("NONE");
    var qr = file(owner);
    when(media.listByTarget("INVOICE", id, actor)).thenReturn(List.of(qr));
    for (String state : List.of("DRAFT", "VOID")) {
      ledger(state, 1000, 1);
      assertThat(service.view(actor, id).status()).isEqualTo("NOT_PAYABLE");
    }
    ledger("ISSUED", 0, 2);
    assertThat(service.view(actor, id).status()).isEqualTo("NOT_PAYABLE");
    verify(media, never()).getFileContent(any(), any());
  }
  @Test void usesFreshLedgerAfterPartialReceiptAndPreservesManualFallback() throws Exception {
    ledger("ISSUED", 2182000, 1);
    var qr = file(owner);
    when(media.listByTarget("INVOICE", id, actor)).thenReturn(List.of(qr));
    byte[] png = Base64.getDecoder().decode(InvoiceQrCodec.image(InvoiceQrCodecTests.source()).split(",")[1]);
    when(media.getFileContent(qr.id, actor)).thenReturn(png);
    var before = service.view(actor, id);
    assertThat(before.status()).isEqualTo("READY");
    assertThat(before.transferQr().amount()).isEqualTo(2182000);
    ledger("ISSUED", 182000, 2);
    var after = service.view(actor, id);
    assertThat(after.transferQr().amount()).isEqualTo(182000);
    assertThat(after.transferQr().invoiceRevision()).isEqualTo(2);
    assertThat(after.transferQr().reference()).isEqualTo(before.transferQr().reference());
    when(media.getFileContent(qr.id, actor)).thenReturn(new byte[]{1,2,3});
    var fallback = service.view(actor, id);
    assertThat(fallback.status()).isEqualTo("MANUAL");
    assertThat(fallback.transferQr()).isNull();
    verify(invoices, never()).receive(any(), any(), any());
  }
}
