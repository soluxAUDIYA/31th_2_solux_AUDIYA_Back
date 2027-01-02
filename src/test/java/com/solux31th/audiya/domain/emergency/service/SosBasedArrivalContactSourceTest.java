package com.solux31th.audiya.domain.emergency.service;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.NoSuchBeanDefinitionException;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import java.util.List;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class SosBasedArrivalContactSourceTest {

    @Test
    void usesAllEligibleContactsInSourceOrderAndRefreshesSelection() {
        var sos = mock(SosContactSource.class);
        when(sos.eligibleContacts(7L)).thenReturn(List.of(
                new SosContactSource.Recipient(20L, "01000000002"),
                new SosContactSource.Recipient(10L, "01000000001"),
                new SosContactSource.Recipient(30L, "01000000003")),
                List.of(new SosContactSource.Recipient(10L, "01000000004")));

        try (var context = new AnnotationConfigApplicationContext()) {
            context.registerBean(SosContactSource.class, () -> sos);
            context.register(SosBasedArrivalContactSource.class);
            context.refresh();
            var source = context.getBean(ArrivalContactSource.class);

            assertThat(source.select(7L)).isEqualTo(new ArrivalContactSource.Selection(true, List.of(
                    new ArrivalContactSource.Recipient(20L, "01000000002"),
                    new ArrivalContactSource.Recipient(10L, "01000000001"),
                    new ArrivalContactSource.Recipient(30L, "01000000003"))));
            assertThat(source.select(7L)).isEqualTo(new ArrivalContactSource.Selection(true, List.of(
                    new ArrivalContactSource.Recipient(10L, "01000000004"))));
            verify(sos, times(2)).eligibleContacts(7L);
        }
    }

    @Test
    void returnsEmptySelectionWhenNoContactIsEligible() {
        var sos = mock(SosContactSource.class);
        when(sos.eligibleContacts(7L)).thenReturn(List.of());
        try (var context = new AnnotationConfigApplicationContext()) {
            context.registerBean(SosContactSource.class, () -> sos);
            context.register(SosBasedArrivalContactSource.class);
            context.refresh();
            assertThat(context.getBean(ArrivalContactSource.class).select(7L))
                    .isEqualTo(new ArrivalContactSource.Selection(true, List.of()));
        }
    }

    @Test
    void reportsMissingContactIntegrationRatherThanAnEmptySuccessfulSelection() {
        try (var context = new AnnotationConfigApplicationContext(SosBasedArrivalContactSource.class)) {
            assertThatThrownBy(() -> context.getBean(ArrivalContactSource.class).select(7L))
                    .isInstanceOf(NoSuchBeanDefinitionException.class);
        }
    }
}
