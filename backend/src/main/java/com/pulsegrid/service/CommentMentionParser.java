package com.pulsegrid.service;

import com.pulsegrid.domain.entity.User;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses {@code @Full Name}, {@code @FirstName}, and {@code @email} mentions from comment text
 * against active members of a task's project.
 */
public final class CommentMentionParser {

    private static final Pattern LEADING_TOKEN_PATTERN = Pattern.compile("^([A-Za-z0-9._-]+)");

    private CommentMentionParser() {
    }

    public static List<User> extractMentionedUsers(String commentText, List<User> projectMembers, UUID authorId) {
        if (commentText == null || commentText.isBlank() || projectMembers == null || projectMembers.isEmpty()) {
            return List.of();
        }

        List<User> candidates = projectMembers.stream()
                .filter(u -> u != null && u.getId() != null && !u.getId().equals(authorId))
                .toList();
        if (candidates.isEmpty()) {
            return List.of();
        }

        List<User> byEmailLengthDesc = candidates.stream()
                .filter(u -> u.getEmail() != null && !u.getEmail().isBlank())
                .sorted(Comparator.comparingInt((User u) -> u.getEmail().length()).reversed())
                .toList();

        List<User> byFullNameLengthDesc = candidates.stream()
                .filter(u -> u.getFullName() != null && !u.getFullName().isBlank())
                .sorted(Comparator.comparingInt((User u) -> u.getFullName().trim().length()).reversed())
                .toList();

        Map<UUID, User> mentionedById = new LinkedHashMap<>();

        for (int i = 0; i < commentText.length(); i++) {
            if (commentText.charAt(i) != '@') {
                continue;
            }
            if (i > 0 && !isBoundaryBeforeAt(commentText.charAt(i - 1))) {
                continue;
            }

            String rest = commentText.substring(i + 1);
            if (rest.isEmpty()) {
                continue;
            }

            User emailMatch = findEmailMatch(rest, byEmailLengthDesc);
            if (emailMatch != null) {
                mentionedById.putIfAbsent(emailMatch.getId(), emailMatch);
                continue;
            }

            User fullNameMatch = findFullNameMatch(rest, byFullNameLengthDesc);
            if (fullNameMatch != null) {
                mentionedById.putIfAbsent(fullNameMatch.getId(), fullNameMatch);
                continue;
            }

            Matcher tokenMatcher = LEADING_TOKEN_PATTERN.matcher(rest);
            if (tokenMatcher.find()) {
                String token = tokenMatcher.group(1);
                for (User candidate : candidates) {
                    String firstName = extractFirstName(candidate.getFullName());
                    if (firstName != null && firstName.equalsIgnoreCase(token)) {
                        mentionedById.putIfAbsent(candidate.getId(), candidate);
                    }
                }
            }
        }

        return new ArrayList<>(mentionedById.values());
    }

    private static User findEmailMatch(String rest, List<User> candidates) {
        for (User candidate : candidates) {
            String email = candidate.getEmail().trim();
            if (startsWithIgnoreCase(rest, email) && isEmailEndBoundary(rest, email.length())) {
                return candidate;
            }
        }
        return null;
    }

    private static User findFullNameMatch(String rest, List<User> candidates) {
        for (User candidate : candidates) {
            String fullName = candidate.getFullName().trim();
            if (startsWithIgnoreCase(rest, fullName) && isWordEndBoundary(rest, fullName.length())) {
                return candidate;
            }
        }
        return null;
    }

    private static String extractFirstName(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return null;
        }
        String[] parts = fullName.trim().split("\\s+");
        return parts.length > 0 ? parts[0] : null;
    }

    private static boolean startsWithIgnoreCase(String text, String prefix) {
        return text.length() >= prefix.length()
                && text.substring(0, prefix.length()).toLowerCase(Locale.ROOT)
                .equals(prefix.toLowerCase(Locale.ROOT));
    }

    private static boolean isBoundaryBeforeAt(char c) {
        return Character.isWhitespace(c) || "([<{,;:\"'".indexOf(c) >= 0;
    }

    private static boolean isWordEndBoundary(String rest, int endIndex) {
        if (endIndex >= rest.length()) {
            return true;
        }
        char next = rest.charAt(endIndex);
        return !Character.isLetterOrDigit(next) && next != '_';
    }

    private static boolean isEmailEndBoundary(String rest, int endIndex) {
        if (endIndex >= rest.length()) {
            return true;
        }
        char next = rest.charAt(endIndex);
        return !Character.isLetterOrDigit(next) && "._%+-".indexOf(next) < 0;
    }
}
