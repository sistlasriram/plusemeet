import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { VoiceMessagePlayer } from '../components/VoiceMessagePlayer';

describe('VoiceMessagePlayer', () => {
  it('renders play button and cycles playback speed', async () => {
    const user = userEvent.setup();
    render(<VoiceMessagePlayer src="/api/media/files/sample.webm" durationSeconds={12} />);

    expect(screen.getByRole('button', { name: /play voice note/i })).toBeInTheDocument();
    const speedBtn = screen.getByRole('button', { name: /playback speed/i });
    expect(speedBtn).toHaveTextContent('1x');

    await user.click(speedBtn);
    expect(speedBtn).toHaveTextContent('1.5x');

    await user.click(speedBtn);
    expect(speedBtn).toHaveTextContent('2x');

    await user.click(speedBtn);
    expect(speedBtn).toHaveTextContent('1x');
  });
});
