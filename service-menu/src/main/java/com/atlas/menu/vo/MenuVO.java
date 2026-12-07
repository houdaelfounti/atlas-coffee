package com.atlas.menu.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * GET /menu/drinks: everything the menu page needs in one cached answer. Drinks refer to option
 * groups and values by code; their names and surcharges are listed once in {@code optionGroups}.
 * <p>
 * Every class cached in Redis is a non-final Lombok class holding ArrayLists (not records or
 * List.of): the cache serializer writes each object's class name and needs to rebuild it.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MenuVO {

    private List<CategoryVO> categories;
    private List<OptionGroupVO> optionGroups;
    private List<DrinkVO> drinks;
}
