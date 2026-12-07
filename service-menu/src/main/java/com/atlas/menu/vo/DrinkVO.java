package com.atlas.menu.vo;

import com.atlas.common.dto.LocalizedText;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

/** A menu item. {@code price} is the price with the default options; {@code options} is empty for bakery. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class DrinkVO {

    private Long id;
    private String category;
    private LocalizedText name;
    private LocalizedText description;
    private String image;
    private List<String> tags;
    private BigDecimal price;
    private Integer stock;
    private Boolean onSale;
    private List<DrinkOptionVO> options;
}
