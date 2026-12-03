package com.smartrent.payment.application;

import static org.assertj.core.api.Assertions.*;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class InvoiceQrCodecTests {
  private final UUID invoice = UUID.fromString("53a8594c-acee-4b83-b96d-e8c746ff293f");

  static String source() {
    // Synthetic recipient only. Real account numbers must not enter fixtures or logs.
    String merchant = InvoiceQrCodec.tlv("00", "A000000727")
        + InvoiceQrCodec.tlv("01", "000697042201101234567890")
        + InvoiceQrCodec.tlv("02", "QRIBFTTA");
    return signed("000201010211" + InvoiceQrCodec.tlv("38", merchant)
        + "5303704540410005802VN" + InvoiceQrCodec.tlv("62", "0807OLDNOTE"));
  }

  static String signed(String body) {
    return body + "6304" + InvoiceQrCodec.crc(body + "6304");
  }

  @Test void crcMatchesIndependentCcittFalseTestVector() {
    assertThat(InvoiceQrCodec.crc("123456789")).isEqualTo("29B1");
  }

  @Test void replacesAmountAndNoteAndKeepsExactRecipientThenRoundTripsPng() throws Exception {
    var result = InvoiceQrCodec.transfer(source(), 2182000, invoice);
    var fields = InvoiceQrCodec.parse(result);
    assertThat(fields.get("38")).isEqualTo(InvoiceQrCodec.parse(source()).get("38"));
    assertThat(fields.get("54")).isEqualTo("2182000");
    assertThat(fields.get("01")).isEqualTo("12");
    assertThat(InvoiceQrCodec.parse(fields.get("62"))).containsOnly(entry("08", "SR53A8594CACEE4B83B96DE8C746FF293F"));
    String image = InvoiceQrCodec.image(result);
    assertThat(InvoiceQrCodec.decode(Base64.getDecoder().decode(image.split(",")[1]))).isEqualTo(result);
    assertThat(result.substring(result.length() - 4)).isEqualTo(InvoiceQrCodec.crc(result.substring(0, result.length() - 4)));
    assertThat(InvoiceQrCodec.parse(InvoiceQrCodec.transfer(result, 182000, invoice)).get("54")).isEqualTo("182000");
  }

  @Test void decodesDifferentInvoiceReferencesAndQrMasks() throws Exception {
    for (int i = 0; i < 32; i++) {
      UUID id = UUID.nameUUIDFromBytes(("synthetic-invoice-" + i).getBytes(java.nio.charset.StandardCharsets.UTF_8));
      String payload = InvoiceQrCodec.transfer(source(), 2182000 - i * 1000, id);
      byte[] bytes = Base64.getDecoder().decode(InvoiceQrCodec.image(payload).split(",")[1]);
      assertThat(InvoiceQrCodec.decode(bytes)).isEqualTo(payload);
    }
  }

  @Test void rejectsInvalidCrcOtherCurrenciesOtherTransferSchemesAndZeroAmounts() {
    assertThatThrownBy(() -> InvoiceQrCodec.transfer(source().replace("970422", "970415"), 1000, invoice)).isInstanceOf(IllegalArgumentException.class);
    for (String input : new String[]{"https://bank.example/qr", "0002016304FFFF", signed("00020153038405802VN"),
        signed(source().substring(0, source().length()-8).replace("QRIBFTTA", "QRIBFTTC")),
        signed(source().substring(0, source().length()-8) + "550201"),
        signed(source().substring(0, source().length()-8) + "5403100")}) {
      assertThatThrownBy(() -> InvoiceQrCodec.transfer(input, 1000, invoice)).isInstanceOf(IllegalArgumentException.class);
    }
    assertThatThrownBy(() -> InvoiceQrCodec.transfer(source(), 0, invoice)).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> InvoiceQrCodec.transfer(source(), -1, invoice)).isInstanceOf(IllegalArgumentException.class);
  }
}
