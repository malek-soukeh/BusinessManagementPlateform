package com.businessmanagementplateform.backend.document;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AmountInWordsTest {

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(delimiter = '|', value = {
            "0|zéro",
            "1|un",
            "16|seize",
            "17|dix-sept",
            "20|vingt",
            "21|vingt et un",
            "22|vingt-deux",
            "61|soixante et un",
            "70|soixante-dix",
            "71|soixante et onze",
            "77|soixante-dix-sept",
            "80|quatre-vingts",
            "81|quatre-vingt-un",
            "90|quatre-vingt-dix",
            "91|quatre-vingt-onze",
            "99|quatre-vingt-dix-neuf",
            "100|cent",
            "101|cent un",
            "180|cent quatre-vingts",
            "200|deux cents",
            "201|deux cent un",
            "280|deux cent quatre-vingts",
            "1000|mille",
            "1001|mille un",
            "1230|mille deux cent trente",
            "2000|deux mille",
            "21000|vingt et un mille",
            "80000|quatre-vingt mille",
            "200000|deux cent mille",
            "1000000|un million",
            "2000000|deux millions",
            "200000000|deux cents millions",
            "1000000000|un milliard",
            "3500000|trois millions cinq cent mille",
            "999999999999|neuf cent quatre-vingt-dix-neuf milliards neuf cent quatre-vingt-dix-neuf millions neuf cent quatre-vingt-dix-neuf mille neuf cent quatre-vingt-dix-neuf"
    })
    void number_followsTheFrenchSpellingRules(long number, String words) {
        assertThat(AmountInWords.number(number)).isEqualTo(words);
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(delimiter = '|', value = {
            "1230.500|Mille deux cent trente dinars et cinq cents millimes",
            "1|Un dinar",
            "1.001|Un dinar et un millime",
            "0.250|Deux cent cinquante millimes",
            "0|Zéro dinar",
            "5356.000|Cinq mille trois cent cinquante-six dinars",
            "1000000|Un million de dinars",
            "2000000.080|Deux millions de dinars et quatre-vingts millimes",
            "1000200|Un million deux cents dinars",
            "119.0004|Cent dix-neuf dinars"
    })
    void dinars_writesTheDinarsAndTheMillimes(BigDecimal amount, String words) {
        assertThat(AmountInWords.dinars(amount)).isEqualTo(words);
    }

    @Test
    void dinars_refusesANegativeAmount() {
        assertThatThrownBy(() -> AmountInWords.dinars(new BigDecimal("-1")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void number_refusesAnAmountOutOfRange() {
        assertThatThrownBy(() -> AmountInWords.number(1_000_000_000_000L))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
