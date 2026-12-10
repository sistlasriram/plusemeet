import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { describe, expect, it, vi } from 'vitest';
import { authApi } from '../api/authApi';
import { VerifyOtpPage } from '../pages/VerifyOtpPage';

vi.mock('../api/authApi', () => ({
  authApi: {
    verifyOtp: vi.fn(),
    resendOtp: vi.fn(),
  },
}));

describe('VerifyOtpPage', () => {
  it('displays dynamic OTP from registration state, fills input, and updates OTP on resend', async () => {
    const user = userEvent.setup();
    vi.mocked(authApi.resendOtp).mockResolvedValue({
      message: 'A new verification code has been sent to your email.',
      devOtp: '654321',
    });

    render(
      <MemoryRouter
        initialEntries={[
          {
            pathname: '/verify-otp',
            search: '?email=alice%40example.com',
            state: { devOtp: '194827', info: 'Registration successful.' },
          },
        ]}
      >
        <Routes>
          <Route path="/verify-otp" element={<VerifyOtpPage />} />
        </Routes>
      </MemoryRouter>
    );

    expect(screen.getByTestId('live-dev-otp')).toHaveTextContent('194827');

    await user.click(screen.getByRole('button', { name: /Use OTP/i }));
    expect(screen.getByPlaceholderText('••••••')).toHaveValue('194827');

    await user.click(screen.getByRole('button', { name: /Resend code/i }));
    expect(await screen.findByTestId('live-dev-otp')).toHaveTextContent('654321');
  });
});
