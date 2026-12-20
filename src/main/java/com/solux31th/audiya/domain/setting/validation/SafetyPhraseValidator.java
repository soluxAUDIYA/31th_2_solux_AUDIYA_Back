package com.solux31th.audiya.domain.setting.validation;

import com.solux31th.audiya.domain.setting.exception.SettingException;
import com.solux31th.audiya.global.exception.BusinessException;
import java.text.Normalizer;
import java.util.Locale;
import org.springframework.stereotype.Component;

/** 문구 등록 전 문자 기반 검사 */
@Component
public class SafetyPhraseValidator {

  // 임시 값(75%). 사용하는 모델의 실제 발화 테스트 결과에 따라 조정 필요
  private static final double SIMILARITY_THRESHOLD = 0.75;

  public void validate(String sosMessage, String safeMessage) {
    String sos = normalize(sosMessage);
    String safe = normalize(safeMessage);
    if (sos.isEmpty() || safe.isEmpty()) {
      throw new BusinessException(SettingException.INVALID_SAFETY_PHRASE);
    }

    if (sos.contains(safe) || safe.contains(sos)
        || similarity(sos, safe) >= SIMILARITY_THRESHOLD) {
      throw new BusinessException(SettingException.SIMILAR_SAFETY_PHRASES);
    }
  }

  // 비교용 문자열만 정규화. 원문 저장 값은 변경하지 않음.
  private String normalize(String value) {
    if (value == null) {
      return "";
    }
    return Normalizer.normalize(value, Normalizer.Form.NFKC)
      .toLowerCase(Locale.ROOT)
      .replaceAll("[^\\p{L}\\p{N}\\p{M}]", "");
  }

  private double similarity(String first, String second) {
    int[] left = first.codePoints().toArray();
    int[] right = second.codePoints().toArray();
    int[] previous = new int[right.length + 1];
    for (int j = 0; j <= right.length; j++) {
      previous[j] = j;
    }
    for (int i = 1; i <= left.length; i++) {
      int[] current = new int[right.length + 1];
      current[0] = i;
      for (int j = 1; j <= right.length; j++) {
        int substitution = previous[j - 1] + (left[i - 1] == right[j - 1] ? 0 : 1);
        current[j] = Math.min(substitution, Math.min(previous[j] + 1, current[j - 1] + 1));
      }
      previous = current;
    }
    return 1.0 - (double) previous[right.length] / Math.max(left.length, right.length);
  }
}
