package com.smartrent.payment.application;

import com.google.zxing.*;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.HybridBinarizer;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import javax.imageio.ImageIO;

/** Local-only NAPAS account-transfer QR conversion. Never changes the recipient. */
final class InvoiceQrCodec {
  private InvoiceQrCodec() {}

  static String decode(byte[] image) throws Exception {
    var bitmap = ImageIO.read(new ByteArrayInputStream(image));
    if (bitmap == null) throw new IllegalArgumentException();
    return new MultiFormatReader().decode(new BinaryBitmap(new HybridBinarizer(
        new BufferedImageLuminanceSource(bitmap))), Map.of(
            DecodeHintType.POSSIBLE_FORMATS, java.util.List.of(BarcodeFormat.QR_CODE),
            DecodeHintType.TRY_HARDER, true)).getText();
  }

  static String image(String payload) throws Exception {
    var matrix = new MultiFormatWriter().encode(payload, BarcodeFormat.QR_CODE, 480, 480,
        Map.of(EncodeHintType.MARGIN, 4, EncodeHintType.ERROR_CORRECTION,
            com.google.zxing.qrcode.decoder.ErrorCorrectionLevel.M));
    var bytes = new ByteArrayOutputStream();
    MatrixToImageWriter.writeToStream(matrix, "PNG", bytes);
    return "data:image/png;base64," + Base64.getEncoder().encodeToString(bytes.toByteArray());
  }

  static String reference(UUID invoice) {
    return "SR" + invoice.toString().replace("-", "").toUpperCase(Locale.ROOT);
  }

  static String transfer(String source, long amount, UUID invoice) {
    if (amount <= 0 || source == null || source.length() > 3000
        || !source.matches("[ -~]+") || !source.matches(".*6304[0-9A-Fa-f]{4}$")) {
      throw new IllegalArgumentException();
    }
    String prefix = source.substring(0, source.length() - 4);
    if (!crc(prefix).equalsIgnoreCase(source.substring(source.length() - 4))) {
      throw new IllegalArgumentException();
    }
    var fields = parse(source);
    var merchant = parse(fields.get("38"));
    var recipient = parse(merchant.get("01"));
    if (!"01".equals(fields.get("00")) || !"704".equals(fields.get("53"))
        || !"VN".equals(fields.get("58")) || !"A000000727".equals(merchant.get("00"))
        || !"QRIBFTTA".equals(merchant.get("02"))
        || !recipient.getOrDefault("00", "").matches("[0-9]{6}")
        || !recipient.getOrDefault("01", "").matches("[A-Za-z0-9]{1,32}")
        || fields.containsKey("55") || fields.containsKey("56") || fields.containsKey("57")
        || fields.containsKey("64") || fields.keySet().stream().anyMatch(key ->
            key.compareTo("26") >= 0 && key.compareTo("51") <= 0 && !key.equals("38"))) {
      throw new IllegalArgumentException();
    }
    // Replace old invoice-specific identifiers; never carry a previous bill's reference forward.
    fields.put("01", "12");
    fields.put("54", Long.toString(amount));
    fields.put("62", tlv("08", reference(invoice)));
    fields.remove("63");
    StringBuilder result = new StringBuilder();
    fields.entrySet().stream().sorted(Map.Entry.comparingByKey())
        .forEach(e -> result.append(tlv(e.getKey(), e.getValue())));
    result.append("6304");
    return result + crc(result.toString());
  }

  static LinkedHashMap<String, String> parse(String input) {
    if (input == null) throw new IllegalArgumentException();
    var result = new LinkedHashMap<String, String>();
    for (int i = 0; i < input.length();) {
      if (i + 4 > input.length() || !input.substring(i, i + 4).matches("[0-9]{4}")) {
        throw new IllegalArgumentException();
      }
      String id = input.substring(i, i + 2);
      int length = Integer.parseInt(input.substring(i + 2, i + 4));
      if (length == 0 || i + 4 + length > input.length()
          || result.putIfAbsent(id, input.substring(i + 4, i + 4 + length)) != null) {
        throw new IllegalArgumentException();
      }
      i += 4 + length;
    }
    return result;
  }

  static String tlv(String id, String value) {
    if (value.length() > 99) throw new IllegalArgumentException();
    return id + String.format(Locale.ROOT, "%02d", value.length()) + value;
  }

  static String crc(String data) {
    int crc = 0xffff;
    for (int i = 0; i < data.length(); i++) {
      crc ^= data.charAt(i) << 8;
      for (int bit = 0; bit < 8; bit++) {
        crc = ((crc & 0x8000) != 0 ? (crc << 1) ^ 0x1021 : crc << 1) & 0xffff;
      }
    }
    return String.format(Locale.ROOT, "%04X", crc);
  }
}
