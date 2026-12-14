package com.atlas.promo.offer;

import com.atlas.common.dto.LocalizedText;
import com.atlas.common.dto.OfferLine;
import com.atlas.common.dto.OfferQuoteDTO;
import com.atlas.common.exception.BizException;
import com.atlas.common.result.ResultCode;
import com.atlas.promo.offer.OfferRule.Kind;
import com.atlas.promo.offer.OfferRule.SlotRule;
import com.atlas.promo.offer.vo.OfferVO;
import com.atlas.promo.offer.vo.OfferVO.GiftVO;
import com.atlas.promo.offer.vo.OfferVO.PickVO;
import com.atlas.promo.offer.vo.OfferVO.SlotVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;

/** Offers for the menu, and the quote service-order asks for when it prices a cart or an order. */
@Service
@RequiredArgsConstructor
public class OfferService {

    /** More items than an order may hold (BR-03 allows 20); anything above is not a real order. */
    private static final int MAX_ITEMS = 50;

    private final OfferCatalog catalog;

    public List<OfferVO> list() {
        int hour = catalog.hourNow();
        return catalog.offers().stream().map(o -> toVO(o, hour)).toList();
    }

    public OfferQuoteDTO quote(List<OfferLine> lines) {
        int items = 0;
        for (OfferLine line : lines == null ? List.<OfferLine>of() : lines) {
            if (line == null || line.getDrinkId() == null || line.getUnitPrice() == null
                    || line.getUnitPrice().signum() < 0 || line.getQuantity() < 1) {
                throw new BizException(ResultCode.BAD_REQUEST, "Each line needs a drinkId, a unit price and a quantity of 1 or more");
            }
            items += line.getQuantity();
        }
        if (items > MAX_ITEMS) {
            throw new BizException(ResultCode.BAD_REQUEST, "At most " + MAX_ITEMS + " items");
        }
        return OfferEngine.quote(catalog.activeNow(), lines);
    }

    // ---------------------------------------------------------------- view

    private static OfferVO toVO(OfferRule o, int hour) {
        GiftVO gift = o.gift() == null ? null : new GiftVO(o.gift().couponCode(), o.gift().couponName(),
                o.gift().discount(), o.gift().minSpend(), o.gift().validDays());
        return new OfferVO(o.code(), o.kind().name(), o.name(), o.description(), benefit(o),
                o.fromHour(), o.toHour(), o.appliesAt(hour), o.kind() == Kind.GIFT, o.maxPerOrder(),
                o.slots().stream().map(s -> new SlotVO(s.items().label(), s.count(), s.percentOff())).toList(),
                gift,
                o.suggestion().stream()
                        .map(p -> new PickVO(p.getDrinkId(), Math.max(1, p.getQuantity()),
                                new LinkedHashMap<>(p.getOptions())))
                        .toList());
    }

    /** "¥6 off" / "立减¥6", "15% off" / "8.5折", "a Babyccino on us" / "送一杯宝宝奇诺", "¥5 off next visit". */
    static LocalizedText benefit(OfferRule o) {
        if (o.kind() == Kind.GIFT) {
            String amount = yuan(o.gift().discount());
            return new LocalizedText(amount + " off next visit", "下次立减" + amount);
        }
        if (o.amountOff().signum() > 0) {
            String amount = yuan(o.amountOff());
            return new LocalizedText(amount + " off", "立减" + amount);
        }
        if (o.percentOff() > 0 && o.slots().stream().allMatch(s -> s.percentOff() == o.percentOff())) {
            return new LocalizedText(o.percentOff() + "% off", zhe(o.percentOff()));
        }
        SlotRule slot = o.slots().stream().filter(s -> s.percentOff() > 0).findFirst().orElseThrow();
        LocalizedText label = slot.items().label();
        return slot.percentOff() == 100
                ? new LocalizedText(label.getEn() + " on us", "送" + label.getZh())
                : new LocalizedText(label.getEn() + " " + slot.percentOff() + "% off", label.getZh() + zhe(slot.percentOff()));
    }

    private static String yuan(BigDecimal amount) {
        return "¥" + amount.stripTrailingZeros().toPlainString();
    }

    /** Chinese discount notation: 15% off is 8.5折 (pay 85%). */
    private static String zhe(int percentOff) {
        return BigDecimal.valueOf(100 - percentOff, 1).stripTrailingZeros().toPlainString() + "折";
    }
}
