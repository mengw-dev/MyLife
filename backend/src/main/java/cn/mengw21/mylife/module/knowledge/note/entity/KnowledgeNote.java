package cn.mengw21.mylife.module.knowledge.note.entity;

import cn.mengw21.mylife.common.entity.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("knowledge_note")
public class KnowledgeNote extends BaseEntity {

    private Long userId;

    /** 所属分类 ID */
    private Long categoryId;

    private String title;

    /** Markdown 正文 */
    private String contentMarkdown;

    private Long version;
}
