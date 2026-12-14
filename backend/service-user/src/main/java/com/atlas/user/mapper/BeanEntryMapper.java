package com.atlas.user.mapper;

import com.atlas.user.entity.BeanEntry;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;

public interface BeanEntryMapper extends BaseMapper<BeanEntry> {

    /** Beans earned from orders since the given time: what decides the level (BR-14). Bonuses don't count. */
    @Select("SELECT COALESCE(SUM(beans), 0) FROM t_bean_ledger "
            + "WHERE user_id = #{userId} AND kind = 'EARN' AND create_time >= #{since}")
    int earnedSince(@Param("userId") Long userId, @Param("since") LocalDateTime since);
}
