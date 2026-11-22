import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { BrowserRouter } from 'react-router-dom';
import { RegisterPage } from '@/features/auth/RegisterPage';
import { authApi } from '@/shared/api';

const { login, navigate } = vi.hoisted(() => ({ login: vi.fn(), navigate: vi.fn() }));
vi.mock('@/shared/context/AuthContext', () => ({ useAuth: () => ({ login }) }));
vi.mock('react-router-dom', async () => ({
  ...await vi.importActual('react-router-dom'),
  useNavigate: () => navigate,
}));

describe('Public tenant registration', () => {
  beforeEach(() => { vi.restoreAllMocks(); login.mockReset(); navigate.mockReset(); });

  it('has no role selector and submits a tenant registration without role', async () => {
    const response = {
      access_token: 'test-token', token_type: 'Bearer',
      user: { id: 'test-user', email: 'new@smartrent.test', role: 'TENANT' as const },
    };
    const register = vi.spyOn(authApi, 'register').mockResolvedValue(response);
    login.mockResolvedValue(response.user);
    render(<BrowserRouter><RegisterPage /></BrowserRouter>);
    expect(screen.queryByRole('combobox')).not.toBeInTheDocument();
    expect(screen.getByText(/Tài khoản chủ trọ được cấp riêng/)).toBeInTheDocument();
    fireEvent.change(screen.getByLabelText(/Địa chỉ Email/), { target: { value: 'new@smartrent.test' } });
    fireEvent.change(screen.getByLabelText(/Họ và tên/), { target: { value: 'Test Tenant' } });
    fireEvent.change(screen.getByLabelText(/^Mật khẩu/), { target: { value: 'unit-test-password' } });
    fireEvent.change(screen.getByLabelText(/Xác nhận mật khẩu/), { target: { value: 'unit-test-password' } });
    fireEvent.click(screen.getByRole('button', { name: /Đăng ký tài khoản/ }));
    await waitFor(() => expect(register).toHaveBeenCalledWith({
      email: 'new@smartrent.test', password: 'unit-test-password', full_name: 'Test Tenant',
      phone_number: undefined,
    }));
    await waitFor(() => expect(navigate).toHaveBeenCalledWith('/tenant/dashboard', { replace: true }));
  });
});
