package com.pulsemeet.model;

import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Document(collection = "users")
public class User {

    @Id
    private String id;

    private String name;

    @Indexed(unique = true)
    private String email;

    private String passwordHash;

    private String avatarUrl;

    private String about;

    @Indexed(sparse = true)
    private String googleId;

    private boolean emailVerified;

    private Set<String> roles = new HashSet<>(Set.of("ROLE_USER"));

    private Set<String> blockedUserIds = new HashSet<>();

    private List<String> fcmTokens = new ArrayList<>();

    private boolean emailDigestEnabled = true;

    @Indexed(sparse = true)
    private String digestUnsubscribeToken;

    private Instant lastDigestSentAt;

    private String publicKeyJwk;

    private String e2eeKeyBackup;

    private Instant e2eeKeyBackupUpdatedAt;

    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;

    public User() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }

    public String getAvatarUrl() { return avatarUrl; }
    public void setAvatarUrl(String avatarUrl) { this.avatarUrl = avatarUrl; }

    public String getAbout() { return about; }
    public void setAbout(String about) { this.about = about; }

    public String getGoogleId() { return googleId; }
    public void setGoogleId(String googleId) { this.googleId = googleId; }

    public boolean isEmailVerified() { return emailVerified; }
    public void setEmailVerified(boolean emailVerified) { this.emailVerified = emailVerified; }

    public Set<String> getRoles() { return roles; }
    public void setRoles(Set<String> roles) { this.roles = roles; }

    public Set<String> getBlockedUserIds() { return blockedUserIds; }
    public void setBlockedUserIds(Set<String> blockedUserIds) { this.blockedUserIds = blockedUserIds; }

    public List<String> getFcmTokens() { return fcmTokens; }
    public void setFcmTokens(List<String> fcmTokens) { this.fcmTokens = fcmTokens; }

    public boolean isEmailDigestEnabled() { return emailDigestEnabled; }
    public void setEmailDigestEnabled(boolean emailDigestEnabled) { this.emailDigestEnabled = emailDigestEnabled; }

    public String getDigestUnsubscribeToken() { return digestUnsubscribeToken; }
    public void setDigestUnsubscribeToken(String digestUnsubscribeToken) { this.digestUnsubscribeToken = digestUnsubscribeToken; }

    public Instant getLastDigestSentAt() { return lastDigestSentAt; }
    public void setLastDigestSentAt(Instant lastDigestSentAt) { this.lastDigestSentAt = lastDigestSentAt; }

    public String getPublicKeyJwk() { return publicKeyJwk; }
    public void setPublicKeyJwk(String publicKeyJwk) { this.publicKeyJwk = publicKeyJwk; }

    public String getE2eeKeyBackup() { return e2eeKeyBackup; }
    public void setE2eeKeyBackup(String e2eeKeyBackup) { this.e2eeKeyBackup = e2eeKeyBackup; }

    public Instant getE2eeKeyBackupUpdatedAt() { return e2eeKeyBackupUpdatedAt; }
    public void setE2eeKeyBackupUpdatedAt(Instant e2eeKeyBackupUpdatedAt) { this.e2eeKeyBackupUpdatedAt = e2eeKeyBackupUpdatedAt; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
