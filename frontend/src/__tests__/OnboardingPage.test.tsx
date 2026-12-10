import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { beforeEach, describe, expect, it } from 'vitest';
import { OnboardingPage } from '../pages/OnboardingPage';

describe('OnboardingPage', () => {
  beforeEach(() => {
    localStorage.clear();
    document.documentElement.classList.add('dark');
  });

  it('steps through onboarding slides, toggles Ink/Paper theme, and navigates to register', async () => {
    const user = userEvent.setup();

    render(
      <MemoryRouter initialEntries={['/welcome']}>
        <Routes>
          <Route path="/welcome" element={<OnboardingPage />} />
          <Route path="/register" element={<div>Register Screen</div>} />
          <Route path="/login" element={<div>Login Screen</div>} />
        </Routes>
      </MemoryRouter>
    );

    expect(screen.getByText('Quietly connected, in real time.')).toBeInTheDocument();
    expect(screen.getByText('Ink')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /Toggle Ink and Paper theme/i }));
    expect(screen.getByText('Paper')).toBeInTheDocument();
    expect(document.documentElement.classList.contains('dark')).toBe(false);

    await user.click(screen.getByRole('button', { name: /Continue/i }));
    expect(screen.getByText('Video rooms that feel calm.')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /Continue/i }));
    expect(screen.getByText('Private by default, everywhere.')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /Get started/i }));
    expect(screen.getByText('Register Screen')).toBeInTheDocument();
    expect(localStorage.getItem('murmur_onboarded')).toBe('1');
  });

  it('supports Skip to last step and Sign in to workspace navigation', async () => {
    const user = userEvent.setup();

    render(
      <MemoryRouter initialEntries={['/welcome']}>
        <Routes>
          <Route path="/welcome" element={<OnboardingPage />} />
          <Route path="/login" element={<div>Login Screen</div>} />
        </Routes>
      </MemoryRouter>
    );

    await user.click(screen.getByRole('button', { name: /Skip/i }));
    expect(screen.getByText('Private by default, everywhere.')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /Sign in to workspace/i }));
    expect(screen.getByText('Login Screen')).toBeInTheDocument();
  });
});
