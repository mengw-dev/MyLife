package cn.mengw21.mylife.module.trash.controller;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.api.PageResponse;
import cn.mengw21.mylife.module.trash.service.DeletedRecordService;
import cn.mengw21.mylife.module.trash.vo.DeletedRecordVO;
import cn.mengw21.mylife.module.trash.vo.RestoreResultVO;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/deleted-records")
@RequiredArgsConstructor
@Validated
public class DeletedRecordController {

    private final DeletedRecordService service;

    @Operation(summary = "分页读取当前账号最近删除的记录")
    @GetMapping
    public ApiResponse<PageResponse<DeletedRecordVO>> page(
        @RequestParam(defaultValue = "1") @Min(1) int page,
        @RequestParam(defaultValue = "20") @Min(1) @Max(100) int pageSize
    ) {
        return ApiResponse.success(service.page(page, pageSize));
    }

    @Operation(summary = "恢复记录和仍有效的关联")
    @PostMapping("/{id}/restore")
    public ApiResponse<RestoreResultVO> restore(@PathVariable long id) {
        return ApiResponse.success(service.restore(id));
    }

    @Operation(summary = "彻底删除一条已删除记录")
    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable long id) {
        service.deletePermanently(id);
        return ApiResponse.success(null);
    }
}
