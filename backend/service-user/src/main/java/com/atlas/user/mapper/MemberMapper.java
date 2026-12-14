package com.atlas.user.mapper;

import com.atlas.user.entity.Member;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

public interface MemberMapper extends BaseMapper<Member> {

    @Update("UPDATE t_member SET beans = beans + #{beans}, lifetime_beans = lifetime_beans + #{beans}, "
            + "update_time = #{now} WHERE user_id = #{userId}")
    int addBeans(@Param("userId") Long userId, @Param("beans") int beans, @Param("now") LocalDateTime now);

    /** One conditional UPDATE: 0 rows when the balance is too low, so beans never go below zero (BR-15). */
    @Update("UPDATE t_member SET beans = beans - #{beans}, update_time = #{now} "
            + "WHERE user_id = #{userId} AND beans >= #{beans}")
    int spendBeans(@Param("userId") Long userId, @Param("beans") int beans, @Param("now") LocalDateTime now);
}
