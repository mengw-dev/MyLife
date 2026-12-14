package cn.mengw21.mylife.module.auth.mapper;

import cn.mengw21.mylife.module.auth.entity.User;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface UserMapper extends BaseMapper<User> {
    @Select("SELECT id FROM t_user WHERE id = #{userId} FOR UPDATE")
    Long selectUserIdForUpdate(long userId);

    @Select("SELECT session_version FROM t_user WHERE id = #{userId} AND status = 1")
    Long selectActiveSessionVersion(long userId);
}
