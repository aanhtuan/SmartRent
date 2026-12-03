package com.smartrent.assistant.application;

import com.smartrent.aiintegration.application.AiInvalid;
import java.util.*;
import java.util.regex.Pattern;

public final class GroundedText {
  private GroundedText() {}
  private static final Pattern REF = Pattern.compile("\\{\\{fact:([a-zA-Z0-9_:.\\-]+)}}");
  private static final Pattern RAW_NUMBER = Pattern.compile("[\\p{N}]|(?iu)\\b(?:đồng|triệu|tỷ|vnd|usd)\\b");
  private static final Pattern CONTACT = Pattern.compile("(?iu)https?://|www\\.|[a-z0-9._%+-]+@[a-z0-9.-]+\\.[a-z]{2,}");
  private static final Pattern CONFIRMATION = Pattern.compile("(?iu)(?:tôi|chúng tôi|hai bên)\\s+(?:đã|đồng ý|xác nhận)|đã thanh toán hết|đã hoàn cọc|đã chuyển cọc|hợp đồng đã có hiệu lực|yêu cầu đã hoàn thành");
  public static String render(String input, Map<String,String> facts) {
    if (input == null) throw new AiInvalid();
    var matcher = REF.matcher(input); var out = new StringBuffer();
    while (matcher.find()) {
      var value = facts.get(matcher.group(1));
      if (value == null) throw new AiInvalid();
      matcher.appendReplacement(out, java.util.regex.Matcher.quoteReplacement(value));
    }
    matcher.appendTail(out);
    var prose = REF.matcher(input).replaceAll("");
    if (prose.contains("{{") || prose.contains("}}") || RAW_NUMBER.matcher(prose).find() || CONTACT.matcher(prose).find() || CONFIRMATION.matcher(prose).find()) throw new AiInvalid();
    return out.toString();
  }
}
