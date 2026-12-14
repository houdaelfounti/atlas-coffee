package com.atlas.promo.event.vo;

import java.util.List;

/** The customer's advent calendar; event is null (and doors empty) when no event runs. */
public record AdventVO(EventVO event, List<DoorVO> doors, int opened) {
}
