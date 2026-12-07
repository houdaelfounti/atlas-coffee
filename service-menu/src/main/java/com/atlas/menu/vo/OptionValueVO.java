package com.atlas.menu.vo;

import com.atlas.common.dto.LocalizedText;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class OptionValueVO {

    private String code;
    private LocalizedText name;
    private BigDecimal priceDelta;
}
