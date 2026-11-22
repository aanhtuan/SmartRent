import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import { BrowserRouter } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { AuthProvider } from '@/shared/context/AuthContext';
import { LoginPage } from '@/features/auth/LoginPage';
import { authApi } from '@/shared/api';

const mockNavigate = vi.fn();
vi.mock('react-router-dom', async () => {
  const actual = await vi.importActual('react-router-dom');
  return {
    ...actual,
    useNavigate: () => mockNavigate,
    useLocation: () => ({ state: null }),
  };
});

describe('LoginPage', () => {
  let queryClient: QueryClient;

  beforeEach(() => {
    queryClient = new QueryClient();
    vi.restoreAllMocks();
    mockNavigate.mockReset();
  });

  const renderComponent = () =>
    render(
      <QueryClientProvider client={queryClient}>
        <BrowserRouter>
          <AuthProvider>
            <LoginPage />
          </AuthProvider>
        </BrowserRouter>
      </QueryClientProvider>
    );

  it('renders login form with title and inputs', () => {
    renderComponent();
    expect(screen.getByText('SmartRent')).toBeInTheDocument();
    expect(screen.getByText('Đăng nhập tài khoản')).toBeInTheDocument();
    expect(screen.getByLabelText(/Email/i)).toBeInTheDocument();
    expect(screen.getByLabelText(/^Mật khẩu/i)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Đăng nhập/i })).toBeInTheDocument();
  });

  it('shows internal account guidance without registration or demo accounts', () => {
    renderComponent();
    expect(screen.getByText(/Tài khoản người thuê do chủ trọ cấp/)).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /Đăng ký/ })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /mẫu/ })).not.toBeInTheDocument();
  });

  it('submits credentials and redirects to landlord dashboard on success', async () => {
    vi.spyOn(authApi, 'login').mockResolvedValue({
      access_token: 'fake-token',
      token_type: 'Bearer',
      user: {
        id: '123',
        email: 'landlord.one@smartrent.test',
        role: 'LANDLORD',
      },
    });

    renderComponent();
    fireEvent.change(screen.getByLabelText(/Email/i), { target: { value: 'landlord.one@smartrent.test' } });
    fireEvent.change(screen.getByLabelText(/^Mật khẩu/i), {
      target: { value: 'synthetic-unit-fixture' },
    });
    fireEvent.click(screen.getByRole('button', { name: /Đăng nhập/i }));

    await waitFor(() => {
      expect(mockNavigate).toHaveBeenCalledWith('/landlord/dashboard', { replace: true });
    });
  });
});
