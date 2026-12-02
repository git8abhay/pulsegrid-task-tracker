package com.pulsegrid.service;

import com.pulsegrid.domain.entity.User;
import com.pulsegrid.domain.enums.Role;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class CommentMentionParserTest {

    @Test
    void parsesFullNameFirstNameAndEmailDeduplicatesAndExcludesAuthor() {
        User abhay = user("abhay@pulsegrid.io", "Abhay Chauhan", Role.MANAGER);
        User yash = user("yash@pulsegrid.io", "Yash Gupta", Role.MEMBER);
        User aditi = user("aditi@pulsegrid.io", "Aditi Yadav", Role.MEMBER);
        User snehil = user("snehil@pulsegrid.io", "Snehil Saxena", Role.MEMBER);

        List<User> members = List.of(abhay, yash, aditi, snehil);

        String comment = "Hey @Yash Gupta, please sync with @aditi@pulsegrid.io and @snehil! "
                + "Also @yash check this; @Abhay Chauhan authored this and email yash@pulsegrid.io is bare.";

        List<User> mentions = CommentMentionParser.extractMentionedUsers(comment, members, abhay.getId());

        assertThat(mentions)
                .extracting(User::getEmail)
                .containsExactly("yash@pulsegrid.io", "aditi@pulsegrid.io", "snehil@pulsegrid.io");
    }

    @Test
    void ignoresNonMembersAndBareEmailsWithoutLeadingAt() {
        User abhay = user("abhay@pulsegrid.io", "Abhay Chauhan", Role.MANAGER);
        User yash = user("yash@pulsegrid.io", "Yash Gupta", Role.MEMBER);

        List<User> mentions = CommentMentionParser.extractMentionedUsers(
                "Contact yash@pulsegrid.io or @Vishu Srivastava when ready.",
                List.of(abhay, yash),
                abhay.getId()
        );

        assertThat(mentions).isEmpty();
    }

    private User user(String email, String fullName, Role role) {
        return User.builder()
                .id(UUID.randomUUID())
                .email(email)
                .fullName(fullName)
                .role(role)
                .avatarColor("#0D9488")
                .build();
    }
}
