package com.atlas.menu.vo;

import com.atlas.common.dto.LocalizedText;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CategoryVO {

    private String code;
    private LocalizedText name;
}
