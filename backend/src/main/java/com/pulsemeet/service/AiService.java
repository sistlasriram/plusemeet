package com.pulsemeet.service;

import com.pulsemeet.dto.ai.AiResponses;

public interface AiService {

    AiResponses summarizeChat(String userId, String chatId, int messageLimit);

    AiResponses suggestSmartReplies(String userId, String chatId);

    AiResponses translateMessage(String userId, String text, String targetLanguage);

    AiResponses generateMeetingNotes(String userId, String meetingCode, String transcript);
}
