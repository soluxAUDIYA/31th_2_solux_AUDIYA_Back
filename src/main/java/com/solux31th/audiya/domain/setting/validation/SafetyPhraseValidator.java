package com.solux31th.audiya.domain.setting.validation;

import com.solux31th.audiya.domain.setting.exception.SettingException;
import com.solux31th.audiya.global.exception.BusinessException;
import java.text.Normalizer;
import java.util.Locale;
import org.springframework.stereotype.Component;
import java.util.regex.Pattern;

/** 문구 등록 전 문자 기반 검사 */
@Component
public class SafetyPhraseValidator {

  // 임시 값(75%). 사용하는 모델의 실제 발화 테스트 결과에 따라 조정 필요
  private static final double SIMILARITY_THRESHOLD = 0.75;
  // 정규화 후 두 문구 모두 3자 이하이고, 한 번의 추가/삭제/교체로 같아지면 차단함
  private static final int SHORT_PHRASE_MAX_LENGTH = 3;

  private static final Pattern LETTER_OR_NUMBER = Pattern.compile("[\\p{L}\\p{N}]");

  public void validate(String sosMessage, String safeMessage) {
    String sos = normalize(sosMessage);
    String safe = normalize(safeMessage);
    
    if (!LETTER_OR_NUMBER.matcher(sos).find()
      || !LETTER_OR_NUMBER.matcher(safe).find()) {
    throw new BusinessException(
      SettingException.INVALID_SAFETY_PHRASE
    );
  }

    // 자모 분해 전 코드 포인트 수로 길이를 판단. 음절당 1자.
    int sosLength = sos.codePointCount(0, sos.length());
    int safeLength = safe.codePointCount(0, safe.length());
    int maxLength = Math.max(sosLength, safeLength);

    double syllableSimilarity = similarity(sos, safe);

    // 3자 이하에서는 한 글자 차이로 75% 미만이 되어 별도 기준을 적용함
    boolean shortAndSimilar =
      maxLength <= SHORT_PHRASE_MAX_LENGTH && editDistance(sos, safe) <= 1;

    String sosJamo = Normalizer.normalize(sos, Normalizer.Form.NFKD);
    String safeJamo = Normalizer.normalize(safe, Normalizer.Form.NFKD);

    // 동일/포함 관계, 짧은 문구, 음절 유사도, 자모 유사도 중 하나라도 해당하면 차단
    boolean similar =
      sos.contains(safe)
        || safe.contains(sos)
        || shortAndSimilar
        || syllableSimilarity >= SIMILARITY_THRESHOLD
        || similarity(sosJamo, safeJamo) >= SIMILARITY_THRESHOLD;

    if (similar) {
      throw new BusinessException(
        SettingException.SIMILAR_SAFETY_PHRASES
      );
    }
  }

  // 비교용 문자열만 정규화. 원문 저장 값은 변경하지 않음.
  private String normalize(String value) {
    if (value == null) {
      return "";
    }
    // NFKC로 통일한 후 영문 대소문자 차이를 없애기
    // 공백, 문장부호는 제외하고 문자, 숫자, 결합 문자는 남김
    return Normalizer.normalize(value, Normalizer.Form.NFKC)
      .toLowerCase(Locale.ROOT)
      .replaceAll("[^\\p{L}\\p{N}\\p{M}]", "");
  }

  // 1 - 편집 거리 / 긴 문자열 길이. 1이면 동일하고 실제 음성 혼동 확률은 아님
  private double similarity(String first, String second) {
    int maxLength = Math.max(
      first.codePointCount(0, first.length()),
      second.codePointCount(0, second.length())
    );

    if (maxLength == 0) {
      return 1.0;
    }

    return 1.0 - (double) editDistance(first, second) / maxLength;
  }

  // Levenshtein 거리: 추가/삭제/교체 각각의 비용을 1로 계산
  private int editDistance(String first, String second) {
    int[] left = first.codePoints().toArray();
    int[] right = second.codePoints().toArray();

    // 전체 표 대신 이전 행과 현재 행만 유지
    int[] previous = new int[right.length + 1];

    // 빈 문자열에서 right의 앞 j글자를 만들려면 j번 추가
    for (int j = 0; j <= right.length; j++) {
      previous[j] = j;
    }

    for (int i = 1; i <= left.length; i++) {
      int[] current = new int[right.length + 1];
      current[0] = i; // left의 앞 i글자를 빈 문자열로 만들 때의 삭제 횟수

      for (int j = 1; j <= right.length; j++) {
        int substitution = previous[j - 1]
          + (left[i - 1] == right[j - 1] ? 0 : 1);

        current[j] = Math.min(
          substitution,
          Math.min(previous[j] + 1, current[j - 1] + 1)
        );
      }

      previous = current;
    }

    return previous[right.length];
  }
}
