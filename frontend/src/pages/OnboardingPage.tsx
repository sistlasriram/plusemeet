import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { ThemeTogglePill } from '../components/ThemeTogglePill';
import { markOnboardingCompleted } from '../utils/theme';

const SLIDES = [
  {
    title: 'Quietly connected, in real time.',
    body: 'Calm threads, instant voice notes, and warm video rooms designed to keep your team focused.',
    cta: 'Continue',
  },
  {
    title: 'Video rooms that feel calm.',
    body: 'Drop into crystal-clear rooms with a single code, adaptive audio, and glassmorphic controls.',
    cta: 'Continue',
  },
  {
    title: 'Private by default, everywhere.',
    body: 'End-to-end encrypted conversations and meetings synced across mobile and desktop web.',
    cta: 'Get started',
  },
];

const HERO_IMAGE_URL =
  'https://lh3.googleusercontent.com/aida/ALJJyrCyGyzC6iWZsgMuIkwC7lM6qxzeVdok2bt_gHRHu9XYf2bQ9QRa8rM1P13KisfaAgxdv_RmHpopV0xCZuVZdvosXtD5FEG3akfayFAmK48NQGa0iMw7ULfczPlZ1dqFvLN5TuphnPJxVl8pl8oTdHqZhux-N8Aa1NjsIEqRHvxTnj03EhhlAJQTZY9qlQx5WR6mPc1OtgntI5qPGawPfpuIEwqmd_wyPvDHshWlBSKYsxJ2FLM6veWLWsqYTFY7ihk';

export function OnboardingPage() {
  const navigate = useNavigate();
  const [currentStep, setCurrentStep] = useState(0);
  const [heroImgFailed, setHeroImgFailed] = useState(false);

  const activeSlide = SLIDES[currentStep];

  function handleNext() {
    if (currentStep < SLIDES.length - 1) {
      setCurrentStep((s) => s + 1);
      return;
    }
    markOnboardingCompleted();
    navigate('/register');
  }

  function handleSkip() {
    if (currentStep < SLIDES.length - 1) {
      setCurrentStep(SLIDES.length - 1);
      return;
    }
    markOnboardingCompleted();
    navigate('/login');
  }

  function handleSignIn() {
    markOnboardingCompleted();
    navigate('/login');
  }

  return (
    <div className="min-h-screen w-full bg-light-background dark:bg-dark-background text-light-on-surface dark:text-dark-on-surface flex items-center justify-center">
      <div className="min-h-screen md:min-h-0 w-full max-w-[390px] mx-auto px-xl py-lg sm:py-xl flex flex-col justify-between gap-lg sm:gap-xl relative">
        {/* Top Header: Brand Mark, Theme Preview Toggle & Skip */}
        <header className="flex items-center justify-between gap-md">
          <div className="flex items-center gap-sm">
            <div className="w-9 h-9 rounded-md bg-light-surface dark:bg-dark-surface border border-black/10 dark:border-white/[0.08] flex items-center justify-center shadow-[0_0_20px_rgba(255,122,69,0.18)]">
              <svg
                className="w-5 h-5 text-ember"
                viewBox="0 0 24 24"
                fill="none"
                stroke="currentColor"
                strokeWidth="1.75"
                strokeLinecap="round"
                strokeLinejoin="round"
                aria-hidden="true"
              >
                <path d="M4 12a8 8 0 0 1 8-8h0a8 8 0 0 1 8 8v3a4 4 0 0 1-4 4h-1" />
                <path d="M8 12v3" />
                <path d="M12 9v9" />
                <path d="M16 11v4" />
              </svg>
            </div>
            <span className="font-headline text-title-lg text-light-on-surface dark:text-dark-on-surface">
              Murmur
            </span>
          </div>

          <div className="flex items-center gap-sm">
            <ThemeTogglePill />
            <button
              id="skip-btn"
              type="button"
              onClick={handleSkip}
              className="px-md py-xs rounded-full font-label text-label-md text-light-muted dark:text-dark-muted hover:text-light-on-surface dark:hover:text-dark-on-surface transition duration-state-change ease-state-change"
            >
              Skip
            </button>
          </div>
        </header>

        {/* Main Onboarding Stage */}
        <main className="flex flex-col gap-lg sm:gap-xl flex-1 justify-center">
          {/* Visual Hero Card */}
          <section className="relative rounded-card overflow-hidden bg-light-surface dark:bg-dark-surface border border-black/10 dark:border-white/[0.08] shadow-[0_0_32px_rgba(255,122,69,0.08)]">
            <div className="relative h-[215px] sm:h-[245px] w-full overflow-hidden bg-dark-background">
              {/* Built-in Glassmorphic Ember & Teal Wave Backdrop */}
              <div
                aria-hidden="true"
                className="absolute inset-0 bg-[radial-gradient(circle_at_22%_30%,rgba(255,122,69,0.45),transparent_55%),radial-gradient(circle_at_82%_24%,rgba(45,212,191,0.34),transparent_52%),radial-gradient(circle_at_55%_80%,rgba(255,94,98,0.28),transparent_58%)]"
              />
              <svg
                aria-hidden="true"
                viewBox="0 0 390 270"
                className="absolute inset-0 h-full w-full opacity-75"
                preserveAspectRatio="none"
              >
                <defs>
                  <linearGradient id="murmurWave1" x1="0%" y1="0%" x2="100%" y2="100%">
                    <stop offset="0%" stopColor="#FF7A45" stopOpacity="0.65" />
                    <stop offset="50%" stopColor="#FF5E62" stopOpacity="0.35" />
                    <stop offset="100%" stopColor="#2DD4BF" stopOpacity="0.55" />
                  </linearGradient>
                </defs>
                <path
                  d="M-20,165 C60,95 140,210 230,130 C300,70 350,145 410,95 L410,270 L-20,270 Z"
                  fill="url(#murmurWave1)"
                />
                <path
                  d="M-20,120 C75,180 165,60 265,135 C325,180 370,110 410,145"
                  fill="none"
                  stroke="#FF8C5F"
                  strokeOpacity="0.55"
                  strokeWidth="2"
                />
                <path
                  d="M-20,90 C90,40 180,175 280,85 C340,35 380,95 410,65"
                  fill="none"
                  stroke="#2DD4BF"
                  strokeOpacity="0.45"
                  strokeWidth="1.5"
                />
              </svg>

              {!heroImgFailed && (
                <img
                  src={HERO_IMAGE_URL}
                  alt="Abstract dark glassmorphic waves with warm ember and teal light"
                  onError={() => setHeroImgFailed(true)}
                  className="relative w-full h-full object-cover"
                />
              )}
              <div className="absolute inset-0 bg-gradient-to-t from-dark-background/90 via-dark-background/20 to-transparent" />

              {/* Floating Live Presence & Room Pill */}
              <div className="absolute top-lg left-lg right-lg flex items-center justify-between gap-sm">
                <div className="inline-flex items-center gap-sm px-md py-xs rounded-full bg-dark-surface/80 backdrop-blur-md border border-white/[0.08]">
                  <span className="w-2 h-2 rounded-full bg-teal" />
                  <span className="font-mono text-mono-sm text-dark-on-surface tabular-nums">
                    MRM-482-910
                  </span>
                </div>

                <div className="inline-flex items-center gap-xs px-md py-xs rounded-full bg-dark-surface/80 backdrop-blur-md border border-white/[0.08]">
                  <svg
                    className="w-3.5 h-3.5 text-ember"
                    viewBox="0 0 24 24"
                    fill="none"
                    stroke="currentColor"
                    strokeWidth="1.75"
                    strokeLinecap="round"
                    strokeLinejoin="round"
                    aria-hidden="true"
                  >
                    <path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10" />
                  </svg>
                  <span className="font-label text-label-sm text-dark-on-surface">Encrypted</span>
                </div>
              </div>

              {/* Floating Chat & Call Preview Strip */}
              <div className="absolute bottom-lg left-lg right-lg flex flex-col gap-sm">
                <div className="flex items-center justify-between gap-md p-md rounded-lg bg-dark-raised/85 backdrop-blur-md border border-white/[0.08]">
                  <div className="flex items-center gap-md">
                    <div
                      role="img"
                      aria-label="Elena online"
                      className="relative w-10 h-10 rounded-full p-1 ring-2 ring-teal bg-dark-background shrink-0"
                    >
                      <div className="w-full h-full rounded-full bg-dark-surface flex items-center justify-center">
                        <span className="font-label text-label-sm text-dark-on-surface">EV</span>
                      </div>
                      <span className="absolute bottom-0 right-0 w-2.5 h-2.5 rounded-full bg-teal ring-2 ring-dark-background" />
                    </div>

                    <div className="flex flex-col">
                      <span className="font-label text-label-md text-dark-on-surface">
                        Elena Vance
                      </span>
                      <span className="font-body text-body-sm text-dark-muted">
                        Ready for the design review?
                      </span>
                    </div>
                  </div>

                  <div
                    role="img"
                    aria-label="Marcus in call"
                    className="relative w-10 h-10 rounded-full p-1 ring-2 ring-ember shadow-[0_0_16px_rgba(255,122,69,0.35)] bg-dark-background shrink-0"
                  >
                    <div className="w-full h-full rounded-full bg-dark-surface flex items-center justify-center">
                      <span className="font-label text-label-sm text-dark-on-surface">MK</span>
                    </div>
                    <span className="absolute bottom-0 right-0 w-2.5 h-2.5 rounded-full bg-ember ring-2 ring-dark-background" />
                  </div>
                </div>
              </div>
            </div>
          </section>

          {/* Step Copy & Indicators */}
          <section className="flex flex-col gap-lg">
            <div className="flex items-center gap-sm" role="tablist" aria-label="Onboarding steps">
              {SLIDES.map((slide, index) => (
                <button
                  key={slide.title}
                  type="button"
                  role="tab"
                  aria-selected={index === currentStep}
                  aria-label={`Step ${index + 1}`}
                  onClick={() => setCurrentStep(index)}
                  className={
                    index === currentStep
                      ? 'step-dot h-1.5 w-8 rounded-full bg-ember shadow-[0_0_12px_rgba(255,122,69,0.45)] transition duration-state-change ease-state-change'
                      : 'step-dot h-1.5 w-2.5 rounded-full bg-light-outline dark:bg-dark-outline transition duration-state-change ease-state-change'
                  }
                />
              ))}
            </div>

            <div className="flex flex-col gap-md">
              <h1
                id="slide-title"
                className="font-display text-display-lg-mobile text-light-on-surface dark:text-dark-on-surface text-balance"
              >
                {activeSlide.title}
              </h1>
              <p
                id="slide-body"
                className="font-body text-body-lg text-light-muted dark:text-dark-muted text-pretty"
              >
                {activeSlide.body}
              </p>
            </div>
          </section>
        </main>

        {/* Bottom Action Dock */}
        <footer className="flex flex-col gap-md">
          <button
            id="next-btn"
            type="button"
            onClick={handleNext}
            className="w-full inline-flex items-center justify-center gap-sm px-2xl py-lg rounded-xl bg-light-primary dark:bg-dark-primary text-light-on-primary dark:text-dark-on-primary shadow-[0_0_24px_rgba(255,122,69,0.22)] hover:brightness-110 active:scale-[0.98] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ember transition duration-state-change ease-state-change"
          >
            <span id="next-btn-label" className="font-label text-label-lg">
              {activeSlide.cta}
            </span>
            <svg
              className="w-5 h-5"
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              strokeWidth="1.75"
              strokeLinecap="round"
              strokeLinejoin="round"
              aria-hidden="true"
            >
              <path d="M5 12h14" />
              <path d="m12 5 7 7-7 7" />
            </svg>
          </button>

          <button
            type="button"
            onClick={handleSignIn}
            className="w-full inline-flex items-center justify-center gap-sm px-2xl py-lg rounded-xl bg-light-raised/80 dark:bg-dark-raised/80 backdrop-blur-md text-light-on-surface dark:text-dark-on-surface border border-black/10 dark:border-white/[0.08] hover:border-ember/40 active:scale-[0.98] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ember transition duration-state-change ease-state-change"
          >
            <span className="font-label text-label-lg">Sign in to workspace</span>
          </button>
        </footer>
      </div>
    </div>
  );
}
