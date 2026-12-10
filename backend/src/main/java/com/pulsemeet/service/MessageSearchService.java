package com.pulsemeet.service;

import com.pulsemeet.dto.chat.MessageDto;

import java.util.List;

/**
 * Abstraction for message search so MongoDB text search can be swapped for Elasticsearch.
 */
public interface MessageSearchService {
    List<MessageDto> search(String viewerUserId, String query, String chatId, int limit);
}
