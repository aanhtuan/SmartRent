package com.smartrent.notification.application;
final class NotificationMessages {
 private NotificationMessages() {}
 static String message(String type) {return switch(type){
  case "MAINTENANCE_CREATED" -> "Có yêu cầu sửa chữa hoặc phản ánh mới cần tiếp nhận.";
  case "MAINTENANCE_UPDATED" -> "Yêu cầu sửa chữa hoặc phản ánh đã được cập nhật trạng thái.";
  case "PAYMENT_UPDATED" -> "Thông tin hóa đơn hoặc thanh toán đã được cập nhật. Vui lòng kiểm tra chi tiết.";
  case "PAYMENT_REMINDER" -> "Vui lòng kiểm tra hạn thanh toán và công nợ hóa đơn.";
  case "CONTRACT_EVENT" -> "Hợp đồng thuê đã có cập nhật. Vui lòng kiểm tra thông tin.";
  default -> "Có cập nhật mới trong hệ thống SmartRent.";
 };}
}
