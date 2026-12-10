package com.smartrent.notification.application;
final class NotificationMessages {
 private NotificationMessages() {}
 static String message(String type) {return switch(type){
  case "REPAIR_PAYMENT_RECORDED" -> "Chủ trọ đã ghi nhận chuyển khoản phí sửa chữa. Kiểm tra chi tiết thanh toán trong hệ thống.";
  case "TECHNICIAN_ASSIGNED" -> "Bạn có công việc sửa chữa được giao. Mở Việc của tôi để xem.";
  case "TECHNICIAN_UNASSIGNED" -> "Phân công sửa chữa đã kết thúc hoặc được thu hồi.";
  case "TECHNICIAN_REPORT" -> "Thợ đã gửi báo cáo sửa chữa cần kiểm tra.";
  case "TECHNICIAN_REPORT_APPROVED" -> "Chủ trọ đã duyệt kết quả; đang chờ người thuê xác nhận.";
  case "TECHNICIAN_REPORT_REJECTED" -> "Chủ trọ yêu cầu bổ sung kết quả sửa chữa.";
  case "MAINTENANCE_CREATED" -> "Có yêu cầu sửa chữa hoặc phản ánh mới cần tiếp nhận.";
  case "MAINTENANCE_UPDATED" -> "Yêu cầu sửa chữa hoặc phản ánh đã được cập nhật trạng thái.";
  case "UTILITY_USAGE_ALERT" -> "Mức dùng điện hoặc nước tăng từ 50% so với lịch sử. Mở thống kê để xem số liệu và các bước kiểm tra.";
  case "PAYMENT_UPDATED" -> "Thông tin hóa đơn hoặc thanh toán đã được cập nhật. Vui lòng kiểm tra chi tiết.";
  case "PAYMENT_REMINDER" -> "Vui lòng kiểm tra hạn thanh toán và công nợ hóa đơn.";
  case "CONTRACT_EVENT" -> "Hợp đồng thuê đã có cập nhật. Vui lòng kiểm tra thông tin.";
  default -> "Có cập nhật mới trong hệ thống SmartRent.";
 };}
}
