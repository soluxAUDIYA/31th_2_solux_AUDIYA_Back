package com.solux31th.audiya.domain.aicall.port;

import com.solux31th.audiya.domain.auth.entity.User;
import com.solux31th.audiya.domain.setting.entity.SafetySetting;
import com.solux31th.audiya.domain.setting.repository.SafetySettingRepository;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class JpaSafetySettingReaderTest {

    private final SafetySettingRepository settingRepository = mock(SafetySettingRepository.class);
    private final JpaSafetySettingReader reader = new JpaSafetySettingReader(settingRepository);

    @Test
    void 저장한_안전_설정을_돌려준다() {
        SafetySetting setting = new SafetySetting(mock(User.class), "도와줘", "괜찮아", 60, 40);
        when(settingRepository.findByUser_Id(1L)).thenReturn(Optional.of(setting));

        assertThat(reader.findFor(1L)).contains(new SafetySnapshot("도와줘", "괜찮아", 60, 40));
    }

    @Test
    void 설정하지_않았으면_비어_있다() {
        assertThat(reader.findFor(1L)).isEmpty();
    }
}
