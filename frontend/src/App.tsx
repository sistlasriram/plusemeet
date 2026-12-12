import { lazy, Suspense, useEffect } from 'react';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { BACKEND_ORIGIN } from './api/httpClient';
import { CallOverlay } from './components/CallOverlay';
import { ProtectedRoute } from './components/ProtectedRoute';
import { useAuthStore } from './store/authStore';
import { hasCompletedOnboarding } from './utils/theme';
import { MeetingPage } from './pages/MeetingPage';

const ChatPage = lazy(() => import('./pages/ChatPage').then((m) => ({ default: m.ChatPage })));
const LoginPage = lazy(() => import('./pages/LoginPage').then((m) => ({ default: m.LoginPage })));
const OAuth2CallbackPage = lazy(() =>
  import('./pages/OAuth2CallbackPage').then((m) => ({ default: m.OAuth2CallbackPage }))
);
const OnboardingPage = lazy(() =>
  import('./pages/OnboardingPage').then((m) => ({ default: m.OnboardingPage }))
);
const RegisterPage = lazy(() =>
  import('./pages/RegisterPage').then((m) => ({ default: m.RegisterPage }))
);
const VerifyOtpPage = lazy(() =>
  import('./pages/VerifyOtpPage').then((m) => ({ default: m.VerifyOtpPage }))
);

function RouteLoadingFallback() {
  return (
    <div className="flex h-screen w-screen items-center justify-center bg-light-background dark:bg-dark-background text-sm text-light-muted dark:text-dark-muted">
      Loading Murmur...
    </div>
  );
}

function RootEntry() {
  const accessToken = useAuthStore((s) => s.accessToken);
  if (accessToken) {
    return <ChatPage />;
  }
  if (!hasCompletedOnboarding()) {
    return <OnboardingPage />;
  }
  return <Navigate to="/login" replace />;
}

export function App() {
  useEffect(() => {
    if (BACKEND_ORIGIN) {
      void fetch(`${BACKEND_ORIGIN}/actuator/health`).catch(() => {});
    }
  }, []);

  return (
    <BrowserRouter>
      <CallOverlay />
      <Suspense fallback={<RouteLoadingFallback />}>
        <Routes>
          <Route path="/welcome" element={<OnboardingPage />} />
          <Route path="/login" element={<LoginPage />} />
          <Route path="/register" element={<RegisterPage />} />
          <Route path="/verify-otp" element={<VerifyOtpPage />} />
          <Route path="/oauth2/callback" element={<OAuth2CallbackPage />} />

          <Route path="/" element={<RootEntry />} />

          <Route element={<ProtectedRoute />}>
            <Route path="/meet/:code" element={<MeetingPage />} />
          </Route>

          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </Suspense>
    </BrowserRouter>
  );
}

export default App;
