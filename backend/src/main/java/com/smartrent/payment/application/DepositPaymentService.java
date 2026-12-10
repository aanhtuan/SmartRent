package com.smartrent.payment.application;

import com.smartrent.contract.application.ContractAccess;
import com.smartrent.contract.application.ContractOperationQueries;
import com.smartrent.coordination.application.CaseService;
import com.smartrent.identity.application.Actor;
import com.smartrent.inventory.application.InventoryService;
import com.smartrent.payment.domain.PaymentRepository;
import com.smartrent.shared.api.ApiFailure;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Receiving instructions and a tenant's report; only Inventory can record money received. */
@Service
@Profile("!foundation-test")
public class DepositPaymentService {
  private final ContractAccess contracts;
  private final ContractOperationQueries operations;
  private final InventoryService inventory;
  private final PaymentRepository payments;
  private final CaseService cases;
  private final Clock clock;

  public DepositPaymentService(ContractAccess contracts, ContractOperationQueries operations,
      InventoryService inventory, PaymentRepository payments, CaseService cases, Clock clock) {
    this.contracts = contracts;
    this.operations = operations;
    this.inventory = inventory;
    this.payments = payments;
    this.cases = cases;
    this.clock = clock;
  }

  public record Bank(String bankName, String accountNumber, String accountHolderName) {}
  public record Receipt(UUID id, long amount, String status, Instant heldAt,
      long refundAmount, long deductionAmount, String deductionReason) {}
  public record View(Long amount, String reference, String status, Bank bankAccount,
      String qrImageDataUrl, Receipt receipt) {}

  @Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
  public View view(Actor actor, UUID id) {
    actor.requireRentalRole();
    var c = contracts.visible(id, actor);
    var deposit = inventory.getDepositByContract(actor, id);
    String reference = "SD" + id.toString().replace("-", "").toUpperCase(Locale.ROOT);
    if (deposit != null) {
      return new View(c.depositAmount, reference, "RECORDED", null, null,
          new Receipt(deposit.id, deposit.amount, deposit.status, deposit.heldAt,
              deposit.refundAmount, deposit.deductionAmount, deposit.deductionReason));
    }
    if (c.depositAmount == null) return new View(null, reference, "UNSPECIFIED", null, null, null);
    if (c.depositAmount == 0) return new View(0L, reference, "NO_DEPOSIT", null, null, null);
    var renewal = operations.renewal(id);
    if (renewal != null && id.equals(renewal.get("successor_id"))) {
      return new View(c.depositAmount, reference, "RENEWAL", null, null, null);
    }
    if (!Set.of("PENDING_CONFIRMATION", "CONFIRMED", "ACTIVE").contains(c.status)
        || LocalDate.now(clock.withZone(ZoneId.of("Asia/Ho_Chi_Minh"))).isAfter(c.endDate)) {
      return new View(c.depositAmount, reference, "NOT_PAYABLE", null, null, null);
    }
    var bank = payments.findBankAccountByLandlord(contracts.owner(id));
    Bank receiving = bank == null ? null : new Bank(bank.bankName, bank.accountNumber, bank.accountHolderName);
    String qr = null;
    // Invalid legacy bank configuration keeps readable manual details; never invent a recipient.
    if (bank != null && bank.bankBin.matches("[0-9]{6}")
        && bank.accountNumber.matches("[A-Za-z0-9]{1,32}")) {
      try {
        String recipient = InvoiceQrCodec.tlv("00", bank.bankBin)
            + InvoiceQrCodec.tlv("01", bank.accountNumber);
        String merchant = InvoiceQrCodec.tlv("00", "A000000727")
            + InvoiceQrCodec.tlv("01", recipient) + InvoiceQrCodec.tlv("02", "QRIBFTTA");
        String payload = InvoiceQrCodec.tlv("00", "01") + InvoiceQrCodec.tlv("01", "12")
            + InvoiceQrCodec.tlv("38", merchant) + InvoiceQrCodec.tlv("53", "704")
            + InvoiceQrCodec.tlv("54", Long.toString(c.depositAmount))
            + InvoiceQrCodec.tlv("58", "VN")
            + InvoiceQrCodec.tlv("62", InvoiceQrCodec.tlv("08", reference)) + "6304";
        qr = InvoiceQrCodec.image(payload + InvoiceQrCodec.crc(payload));
      } catch (Exception unavailable) {
        qr = null;
      }
    }
    return new View(c.depositAmount, reference, "AWAITING_PAYMENT", receiving, qr, null);
  }

  @Transactional
  public Map<String, Object> report(Actor actor, UUID id, UUID key, String note, Long revision) {
    actor.requireTenant();
    var instructions = view(actor, id);
    if (!"AWAITING_PAYMENT".equals(instructions.status())) {
      throw new ApiFailure(422, "DEPOSIT_NOT_PAYABLE",
          "Không cần báo đóng cọc cho hợp đồng này. Tải lại thông tin tiền cọc.");
    }
    if (note != null && note.length() > 1000) throw ApiFailure.invalid();
    String body = "Người thuê báo đã chuyển tiền cọc: " + instructions.amount() + " VND.\n"
        + "Nội dung chuyển khoản: " + instructions.reference() + ".\n"
        + "Chờ chủ trọ kiểm tra tiền thực nhận; thông báo này chưa xác nhận đã thu cọc."
        + (note == null || note.isBlank() ? "" : "\nGhi chú: " + note.trim());
    return cases.message(actor, "contract", id, key, body, revision);
  }
}
