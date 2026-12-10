import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { MeetingControlsBar } from '../components/MeetingControlsBar';

describe('MeetingControlsBar', () => {
  it('triggers mute, camera, hand raise, reaction, and leave callbacks', async () => {
    const user = userEvent.setup();
    const onToggleMute = vi.fn();
    const onToggleCamera = vi.fn();
    const onToggleHand = vi.fn();
    const onSendReaction = vi.fn();
    const onLeave = vi.fn();
    const onEndForAll = vi.fn();

    render(
      <MeetingControlsBar
        muted={false}
        cameraOff={false}
        screenSharing={false}
        handRaised={false}
        recording={false}
        isHost={true}
        layout="grid"
        bgMode="none"
        showChat={false}
        showHostPanel={false}
        onToggleMute={onToggleMute}
        onToggleCamera={onToggleCamera}
        onToggleScreenShare={vi.fn()}
        onToggleHand={onToggleHand}
        onToggleRecording={vi.fn()}
        onToggleLayout={vi.fn()}
        onCycleBgMode={vi.fn()}
        onSendReaction={onSendReaction}
        onToggleChat={vi.fn()}
        onToggleHostPanel={vi.fn()}
        onLeave={onLeave}
        onEndForAll={onEndForAll}
      />
    );

    await user.click(screen.getByRole('button', { name: /mute microphone/i }));
    expect(onToggleMute).toHaveBeenCalledTimes(1);

    await user.click(screen.getByRole('button', { name: /turn camera off/i }));
    expect(onToggleCamera).toHaveBeenCalledTimes(1);

    await user.click(screen.getByRole('button', { name: /raise hand/i }));
    expect(onToggleHand).toHaveBeenCalledTimes(1);

    await user.click(screen.getByRole('button', { name: /react 👍/i }));
    expect(onSendReaction).toHaveBeenCalledWith('👍');

    await user.click(screen.getByRole('button', { name: /leave meeting/i }));
    expect(onLeave).toHaveBeenCalledTimes(1);

    await user.click(screen.getByRole('button', { name: /end all/i }));
    expect(onEndForAll).toHaveBeenCalledTimes(1);
  });
});
