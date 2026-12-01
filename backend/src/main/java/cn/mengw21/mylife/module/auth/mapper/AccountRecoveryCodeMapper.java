package cn.mengw21.mylife.module.auth.mapper;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface AccountRecoveryCodeMapper {

    @Select("SELECT HEX(code_hash) FROM account_recovery_code WHERE user_id = #{userId} FOR UPDATE")
    String lockCodeHashHex(long userId);

    @Insert("""
        INSERT INTO account_recovery_code (user_id, code_hash)
        VALUES (#{userId}, #{codeHash}) AS recovery
        ON DUPLICATE KEY UPDATE code_hash = recovery.code_hash
        """)
    void replaceCodeHash(long userId, byte[] codeHash);

    @Delete("DELETE FROM account_recovery_code WHERE user_id = #{userId}")
    void deleteCode(long userId);
}
