package com.solux31th.audiya.domain.aicall.port;

import com.solux31th.audiya.domain.setting.repository.SafetySettingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;

// setting 도메인에 저장된 안전 설정을 읽는다
@Component
@RequiredArgsConstructor
public class JpaSafetySettingReader implements SafetySettingReader {

    private final SafetySettingRepository settingRepository;

    @Override
    public Optional<SafetySnapshot> findFor(Long userId) {
        return settingRepository.findByUser_Id(userId)
                .map(setting -> new SafetySnapshot(setting.getSosMessage(), setting.getSafeMessage(),
                        setting.getScreamSensitivity(), setting.getAnomalySensitivity()));
    }
}
