import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { AiContent } from '../../features/contextual-ai/AiContent';
import { draftAiText, readableAiText } from '../../features/contextual-ai/aiText';

describe('AI result presentation', () => {
  it('renders headings, emphasis, paragraphs and checklists with readable semantics', () => {
    render(<AiContent text={'## Khoản cần kiểm tra\n\nĐối chiếu **hóa đơn gốc**.\n\n- Kiểm tra chỉ số điện.\n- Hỏi lại khoản phí.\n\n1. Mở hồ sơ.\n2. Đối chiếu chứng từ.'} />);
    expect(screen.getByRole('heading', {name: 'Khoản cần kiểm tra'})).toBeVisible();
    expect(screen.getByText('hóa đơn gốc').tagName).toBe('STRONG');
    expect(screen.getAllByRole('list')).toHaveLength(2);
    expect(screen.getAllByRole('listitem')).toHaveLength(4);
  });

  it('turns provider HTML into readable text without executing or mounting its elements', () => {
    const {container} = render(<AiContent text={'<h2>Gợi ý</h2><p>Cần <strong>đối chiếu</strong> chỉ số.</p><script>alert(1)</script><img src="https://invalid.test/pixel" onerror="alert(1)"><iframe src="https://invalid.test"></iframe><p>Giữ bản nhập.</p>'} />);
    expect(screen.getByRole('heading', {name: 'Gợi ý'})).toBeVisible();
    expect(screen.getByText('đối chiếu').tagName).toBe('STRONG');
    expect(screen.getByText('Giữ bản nhập.')).toBeVisible();
    expect(container.querySelector('script,img,iframe')).toBeNull();
    expect(container.textContent).not.toContain('alert(1)');
    expect(container.textContent).not.toContain('<p>');
  });

  it('does not turn model URLs into navigable links or load model images', () => {
    const {container} = render(<AiContent text={'Xem [hồ sơ](https://invalid.test) và ![ảnh](https://invalid.test/image.png).'} />);
    expect(container.textContent).toContain('hồ sơ');
    expect(container.querySelector('a,img')).toBeNull();
  });

  it('keeps source quotations verbatim and escaped', () => {
    const text = '<p>Điều khoản **nguyên văn**: 2 < 3 & 5 > 4.</p>';
    const {container} = render(<AiContent text={text} literal />);
    expect(container.textContent).toBe(text);
    expect(container.querySelector('p,strong')).toBeNull();
  });

  it('contains tables in a keyboard-accessible scroll region', () => {
    render(<AiContent text={'| Khoản | Số tiền |\n| --- | --- |\n| Tiền phòng | 3100000 |\n| Điện | 100000 |'} />);
    expect(screen.getByRole('region', {name: 'Bảng trong phản hồi AI'})).toHaveAttribute('tabindex', '0');
    expect(screen.getByRole('columnheader', {name: 'Số tiền'})).toBeVisible();
    expect(screen.getAllByRole('row')).toHaveLength(3);
  });

  it('preserves numerical values, comparison signs and newlines', () => {
    expect(readableAiText('Điện: 3.100.000 đồng\n2 < 3; mức tăng > 5%.')).toBe('Điện: 3.100.000 đồng\n2 < 3; mức tăng > 5%.');
    render(<AiContent text={'```text\nKhông có dữ liệu tháng trước.\n```'} />);
    expect(screen.getByText('Không có dữ liệu tháng trước.').tagName).toBe('PRE');
  });

  it('copies readable draft text without HTML or Markdown formatting', () => {
    expect(draftAiText('<p>Xin làm rõ <strong>khoản phí 100000 đồng</strong>.</p>')).toBe('Xin làm rõ khoản phí 100000 đồng.');
    expect(draftAiText('## Câu hỏi\n\nXin kiểm tra **hóa đơn** và [hồ sơ](https://invalid.test).')).toBe('Câu hỏi\n\nXin kiểm tra hóa đơn và hồ sơ.');
  });
});
