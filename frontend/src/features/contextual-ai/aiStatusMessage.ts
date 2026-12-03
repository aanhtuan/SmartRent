/** Public preview states, without exposing provider payloads or internal errors. */
export function aiStatusMessage(state: string): string {
  switch (state) {
    case 'UNAVAILABLE':
      return 'Dịch vụ AI đang tạm thời không khả dụng. Bạn có thể dùng các nút phía trên để thử lại sau; dữ kiện hồ sơ và thao tác thủ công vẫn dùng được.';
    case 'INVALID':
      return 'Phản hồi AI chưa đáp ứng yêu cầu kiểm tra nên chưa được hiển thị. Bạn vẫn có thể đối chiếu dữ kiện hồ sơ và xử lý thủ công.';
    case 'RATE_LIMITED':
      return 'Đã đạt giới hạn yêu cầu AI. Vui lòng chờ một phút trước khi thử lại; thao tác thủ công vẫn dùng được.';
    default:
      return 'Chưa thể hiển thị kết quả AI. Bạn vẫn có thể đối chiếu dữ kiện hồ sơ và xử lý thủ công.';
  }
}
