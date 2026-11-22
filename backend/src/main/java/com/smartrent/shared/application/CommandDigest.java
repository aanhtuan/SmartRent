package com.smartrent.shared.application;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

/** Length-delimited values avoid ambiguous concatenation in retry receipts. */
public final class CommandDigest {
  private CommandDigest() {}

  public static String of(Object... values) {
    var input = new StringBuilder();
    for (var value : values) {
      String s = String.valueOf(value);
      input.append(s.length()).append(':').append(s);
    }
    try {
      return HexFormat.of()
          .formatHex(
              MessageDigest.getInstance("SHA-256")
                  .digest(input.toString().getBytes(StandardCharsets.UTF_8)));
    } catch (java.security.NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
