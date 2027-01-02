package com.medicare.backend.features.careagent.agent;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.DayOfWeek;
import java.util.Arrays;
import java.util.stream.Collectors;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class AskedWeekdayTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Đặt khám bác sĩ nhi sáng thứ hai|MONDAY",
            "dat kham bac si nhi sang thu hai tuan toi|MONDAY",
            "Đổi phiếu này sang buổi chiều Thứ Ba|TUESDAY",
            "đổi từ thứ hai sang thứ 4|WEDNESDAY",
            "Bé sốt nhẹ từ thứ hai, đặt khám sáng mai|",
            "ho từ tối T7, khám sáng thứ ba|TUESDAY",
            "ho từ chủ nhật tới giờ, khám thứ ba|TUESDAY",
            "sốt từ thứ hai đến thứ tư, khám thứ sáu|FRIDAY",
            "tìm bác sĩ từ thứ hai đến thứ tư|",
            "khám thứ tư thứ sáu đều được|WEDNESDAY,FRIDAY",
            "khám T5 được không|THURSDAY",
            "khám thứ sáu hoặc thứ bảy|FRIDAY,SATURDAY",
            "khám chủ nhật|SUNDAY",
            "khám CN này|SUNDAY",
            "Chọn bác sĩ thứ hai|",
            "bác sĩ thứ hai khám sáng thứ tư|WEDNESDAY",
            "đặt khám ngày mai|",
            "uống T3 500mcg|",
            "đặt khám mùa thu năm nay|",
            "Bé ngã hôm thứ hai, đặt khám sáng mai|",
            "be nga hom thu hai, dat kham sang mai|",
            "Đặt khám sáng mai vì bé ngã hôm thứ hai|",
            "Bé ngã hôm thứ hai, đặt khám sáng thứ tư|WEDNESDAY",
            "Thứ sáu tuần trước bé sốt, đặt khám ngày mai|",
            "chủ nhật vừa rồi bé ho, khám T3|TUESDAY",
            "Đặt khám hôm thứ hai|MONDAY",
            "Đặt khám bác sĩ nhi hôm thứ hai|MONDAY",
            "Hôm thứ hai tới cho bé đi khám|MONDAY",
            "Hôm thứ hai tuần sau tôi rảnh, đặt khám giúp|MONDAY",
            "Đặt khám thứ hai rồi nhắc tôi|MONDAY"})
    void namedDaysAreFound(String question, String days) {
        assertThat(AskedWeekday.in(question)).isEqualTo(days == null ? java.util.Set.of()
                : Arrays.stream(days.split(",")).map(DayOfWeek::valueOf).collect(Collectors.toSet()));
    }
}
