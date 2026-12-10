import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { MessageComposer } from '../components/MessageComposer';

describe('MessageComposer', () => {
  it('sends message on Enter and clears input', async () => {
    const user = userEvent.setup();
    const onSend = vi.fn();

    render(<MessageComposer onSend={onSend} />);

    const input = screen.getByLabelText('Message input');
    await user.type(input, 'Hello team{Enter}');

    expect(onSend).toHaveBeenCalledWith('Hello team');
    expect(input).toHaveValue('');
  });

  it('does not send when disabled', async () => {
    const user = userEvent.setup();
    const onSend = vi.fn();

    render(<MessageComposer disabled={true} onSend={onSend} />);

    const input = screen.getByLabelText('Message input');
    expect(input).toBeDisabled();
    await user.click(screen.getByRole('button', { name: /send message/i }));
    expect(onSend).not.toHaveBeenCalled();
  });
});
