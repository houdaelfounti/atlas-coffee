package com.atlas.menu.vo;

import com.atlas.common.dto.LocalizedText;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** An option group with all its values in display order, e.g. SIZE: Medium, Large +4. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class OptionGroupVO {

    private String code;
    private LocalizedText name;
    private List<OptionValueVO> values;
}
