import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { MessageList } from '../components/MessageList';
import { Message } from '../types';

const sampleMessages: Message[] = [
  {
    id: 'm1',
    chatId: 'c1',
    senderId: 'u1',
    senderName: 'Alice',
    senderAvatarUrl: null,
    clientMessageId: null,
    type: 'TEXT',
    content: 'Hey Bob, how are you?',
    replyToId: null,
    replyTo: null,
    forwardedFrom: null,
    mentions: [],
    reactions: [{ emoji: '👍', userIds: ['u2'] }],
    deliveredTo: ['u1', 'u2'],
    seenBy: ['u1', 'u2'],
    editedAt: null,
    deletedForEveryone: false,
    createdAt: '2026-12-10T10:00:00Z',
  },
  {
    id: 'm2',
    chatId: 'c1',
    senderId: 'u2',
    senderName: 'Bob',
    senderAvatarUrl: null,
    clientMessageId: null,
    type: 'TEXT',
    content: 'Doing great, Alice!',
    replyToId: 'm1',
    replyTo: {
      id: 'm1',
      senderId: 'u1',
      senderName: 'Alice',
      type: 'TEXT',
      contentPreview: 'Hey Bob, how are you?',
      deletedForEveryone: false,
    },
    forwardedFrom: null,
    mentions: [],
    reactions: [],
    deliveredTo: ['u2'],
    seenBy: ['u2'],
    editedAt: null,
    deletedForEveryone: false,
    createdAt: '2026-12-10T10:01:00Z',
  },
];

describe('MessageList', () => {
  it('renders messages, reactions, seen tick, and triggers load older callback', async () => {
    const user = userEvent.setup();
    const onLoadOlder = vi.fn();
    const onReact = vi.fn();

    render(
      <MessageList
        chatId="c1"
        currentUserId="u1"
        messages={sampleMessages}
        hasMore={true}
        loading={false}
        loadingOlder={false}
        onLoadOlder={onLoadOlder}
        onReact={onReact}
      />
    );

    expect(screen.getAllByText('Hey Bob, how are you?').length).toBeGreaterThanOrEqual(1);
    expect(screen.getByText('Doing great, Alice!')).toBeInTheDocument();
    expect(screen.getByLabelText('Seen')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /👍/i }));
    expect(onReact).toHaveBeenCalledWith(sampleMessages[0], '👍');

    await user.click(screen.getByRole('button', { name: /load older messages/i }));
    expect(onLoadOlder).toHaveBeenCalledWith('c1');
  });

  it('shows empty state when there are no messages', () => {
    render(
      <MessageList
        chatId="c1"
        currentUserId="u1"
        messages={[]}
        hasMore={false}
        loading={false}
        loadingOlder={false}
        onLoadOlder={vi.fn()}
      />
    );

    expect(screen.getByText(/no messages yet/i)).toBeInTheDocument();
  });
});
