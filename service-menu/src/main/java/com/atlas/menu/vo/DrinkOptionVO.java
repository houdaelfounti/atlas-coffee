package com.atlas.menu.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** A group this drink offers: the allowed value codes (display order) and the default one. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class DrinkOptionVO {

    private String group;
    private List<String> values;
    private String defaultValue;
}
