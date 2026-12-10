package cn.mengw21.mylife.module.monthprofile.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonSetter;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
public class MonthProfileSaveRequest {

    @Setter
    @PositiveOrZero
    private Long expectedVersion;

    @Setter
    @Size(max = 120, message = "月度标题最长 120 字")
    private String title;

    @Size(max = 10000, message = "月度回顾正文最长 10000 字")
    private String summary;

    @Positive
    private Long coverMediaId;

    @JsonIgnore
    private boolean summarySpecified;

    @JsonIgnore
    private boolean coverMediaIdSpecified;

    @JsonSetter("summary")
    public void setSummary(String summary) {
        this.summary = summary;
        this.summarySpecified = true;
    }

    @JsonSetter("coverMediaId")
    public void setCoverMediaId(Long coverMediaId) {
        this.coverMediaId = coverMediaId;
        this.coverMediaIdSpecified = true;
    }
}
