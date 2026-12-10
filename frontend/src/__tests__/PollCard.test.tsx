import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { PollCard } from '../components/PollCard';
import { Poll } from '../types';

const samplePoll: Poll = {
  id: 'poll-1',
  chatId: 'chat-1',
  createdBy: 'u1',
  question: 'Standup time?',
  allowMultiple: false,
  closed: false,
  options: [
    { id: 'opt_1', text: '9:30 AM', voterIds: ['u1', 'u2'] },
    { id: 'opt_2', text: '10:00 AM', voterIds: [] },
  ],
  createdAt: '2026-12-10T10:00:00Z',
};

describe('PollCard', () => {
  it('renders vote counts, percentages, and fires onVote on click', async () => {
    const user = userEvent.setup();
    const onVote = vi.fn();

    render(<PollCard poll={samplePoll} currentUserId="u1" onVote={onVote} />);

    expect(screen.getByText('Standup time?')).toBeInTheDocument();
    expect(screen.getByText('2 (100%)')).toBeInTheDocument();
    expect(screen.getByText('0 (0%)')).toBeInTheDocument();
    expect(screen.getByText(/2 votes • Single choice/i)).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /10:00 AM/i }));
    expect(onVote).toHaveBeenCalledWith('poll-1', 'opt_2');
  });
});
