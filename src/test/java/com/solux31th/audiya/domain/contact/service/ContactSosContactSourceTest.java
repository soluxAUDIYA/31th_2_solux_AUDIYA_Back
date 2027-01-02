package com.solux31th.audiya.domain.contact.service;

import com.solux31th.audiya.domain.contact.dto.response.SosRecipient;
import com.solux31th.audiya.domain.emergency.service.SosContactSource.Recipient;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ContactSosContactSourceTest {

    private final ContactService contactService = mock(ContactService.class);
    private final ContactSosContactSource source = new ContactSosContactSource(contactService);

    @Test
    void 우선순위_순서대로_연락처_ID와_번호를_넘긴다() {
        when(contactService.findSosContacts(1L)).thenReturn(List.of(
                new SosRecipient(20L, "01000000002", 1),
                new SosRecipient(10L, "01000000001", 2)));

        assertThat(source.eligibleContacts(1L)).containsExactly(
                new Recipient(20L, "01000000002"),
                new Recipient(10L, "01000000001"));
    }

    @Test
    void 대상이_없으면_빈_목록을_돌려준다() {
        when(contactService.findSosContacts(1L)).thenReturn(List.of());

        assertThat(source.eligibleContacts(1L)).isEmpty();
    }
}
