package cn.mengw21.mylife.module.knowledge.category.service.impl;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.module.auth.service.AccountWriteLock;
import cn.mengw21.mylife.module.knowledge.category.dto.KnowledgeCategorySaveRequest;
import cn.mengw21.mylife.module.knowledge.category.entity.KnowledgeCategory;
import cn.mengw21.mylife.module.knowledge.category.mapper.KnowledgeCategoryMapper;
import cn.mengw21.mylife.module.knowledge.category.service.KnowledgeCategoryService;
import cn.mengw21.mylife.module.knowledge.category.vo.KnowledgeCategoryVO;
import cn.mengw21.mylife.module.knowledge.note.entity.KnowledgeNote;
import cn.mengw21.mylife.module.knowledge.note.mapper.KnowledgeNoteMapper;
import cn.mengw21.mylife.security.CurrentUser;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 知识分类服务实现
 */
@Service
@RequiredArgsConstructor
public class KnowledgeCategoryServiceImpl implements KnowledgeCategoryService {

    private static final Long ROOT_ID = 0L;
    private static final int MAX_DEPTH = 21;

    private final KnowledgeCategoryMapper categoryMapper;
    private final KnowledgeNoteMapper noteMapper;
    private final AccountWriteLock accountWriteLock;

    @Override
    public List<KnowledgeCategoryVO> tree() {
        Long userId = CurrentUser.requireUserId();
        return buildCategoryChildren(ROOT_ID, groupCategoriesByParentId(listOwnedCategories(userId)), 1);
    }

    @Override
    @Transactional
    public Long create(KnowledgeCategorySaveRequest request) {
        long userId = accountWriteLock.lockCurrentUser();
        // 新节点没有子树；只查它的祖先。即使归档里有上万兄弟分类，也不重复载入整棵树。
        Long ancestor = request.parentId();
        int depth = 1;
        while (ancestor != null) {
            verifyDepthLimit(++depth);
            ancestor = requireOwnedCategory(userId, ancestor).getParentId();
        }

        KnowledgeCategory category = new KnowledgeCategory();
        category.setUserId(userId);
        applyCategoryFields(category, request);
        categoryMapper.insert(category);
        return category.getId();
    }

    @Override
    @Transactional
    public void update(Long id, KnowledgeCategorySaveRequest request) {
        long userId = accountWriteLock.lockCurrentUser();
        KnowledgeCategory category = requireOwnedCategory(userId, id);
        List<KnowledgeCategory> categories = listOwnedCategories(userId);
        int parentDepth = validateParentAndResolveDepth(categories, request.parentId(), id);
        verifySubtreeDepthLimit(id, parentDepth + 1, groupCategoriesByParentId(categories));

        applyCategoryFields(category, request);
        categoryMapper.updateById(category);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        long userId = accountWriteLock.lockCurrentUser();
        KnowledgeCategory category = requireOwnedCategory(userId, id);

        // 存在子分类 → 409
        Long childCount = categoryMapper.selectCount(
            Wrappers.<KnowledgeCategory>lambdaQuery()
                .eq(KnowledgeCategory::getUserId, category.getUserId())
                .eq(KnowledgeCategory::getParentId, id)
        );
        if (childCount > 0) {
            throw new BusinessException(ApiResponse.CONFLICT, "存在子分类，无法删除");
        }
        // 存在知识笔记 → 409
        Long noteCount = noteMapper.selectCount(
            Wrappers.<KnowledgeNote>lambdaQuery()
                .eq(KnowledgeNote::getUserId, category.getUserId())
                .eq(KnowledgeNote::getCategoryId, id)
        );
        if (noteCount > 0) {
            throw new BusinessException(ApiResponse.CONFLICT, "分类下存在知识笔记，无法删除");
        }

        categoryMapper.deleteById(id);
    }

    /**
     * 校验分类存在且属于当前用户（跨用户 → 404）
     */
    private KnowledgeCategory requireOwnedCategory(Long userId, Long id) {
        KnowledgeCategory category = categoryMapper.selectOne(
            Wrappers.<KnowledgeCategory>lambdaQuery()
                .eq(KnowledgeCategory::getId, id)
                .eq(KnowledgeCategory::getUserId, userId)
        );
        if (category == null) {
            throw new BusinessException(ApiResponse.NOT_FOUND, "分类不存在");
        }
        return category;
    }

    private List<KnowledgeCategory> listOwnedCategories(Long userId) {
        return categoryMapper.selectList(Wrappers.<KnowledgeCategory>lambdaQuery()
            .eq(KnowledgeCategory::getUserId, userId)
            .orderByAsc(KnowledgeCategory::getSortOrder)
            .orderByAsc(KnowledgeCategory::getId));
    }

    private Map<Long, List<KnowledgeCategory>> groupCategoriesByParentId(List<KnowledgeCategory> categories) {
        return categories.stream()

            .collect(Collectors.groupingBy(
                category -> category.getParentId() == null ? ROOT_ID : category.getParentId()
            ));
    }

    private int validateParentAndResolveDepth(List<KnowledgeCategory> categories, Long parentId, Long movingId) {
        if (parentId == null) {
            return 0;
        }
        Map<Long, KnowledgeCategory> byId = categories.stream()
            .collect(Collectors.toMap(KnowledgeCategory::getId, category -> category));
        Set<Long> visited = new HashSet<>();
        Long ancestorId = parentId;
        int depth = 0;
        while (ancestorId != null) {
            if (ancestorId.equals(movingId) || !visited.add(ancestorId)) {
                String message = depth == 0 && ancestorId.equals(movingId)
                    ? "父分类不能是自身" : "父分类不能是自己的子分类";
                throw new BusinessException(ApiResponse.PARAM_ERROR, message);
            }
            KnowledgeCategory ancestor = byId.get(ancestorId);
            if (ancestor == null) {
                throw new BusinessException(ApiResponse.NOT_FOUND, "父分类不存在");
            }
            verifyDepthLimit(++depth);
            ancestorId = ancestor.getParentId();
        }
        return depth;
    }

    private void verifySubtreeDepthLimit(Long id, int depth, Map<Long, List<KnowledgeCategory>> byParent) {
        verifyDepthLimit(depth);
        for (KnowledgeCategory child : byParent.getOrDefault(id, List.of())) {
            verifySubtreeDepthLimit(child.getId(), depth + 1, byParent);
        }
    }

    private void verifyDepthLimit(int depth) {
        if (depth > MAX_DEPTH) {
            throw new BusinessException(ApiResponse.PARAM_ERROR, "知识分类最多支持 " + MAX_DEPTH + " 层");
        }
    }

    private void applyCategoryFields(KnowledgeCategory category, KnowledgeCategorySaveRequest request) {
        category.setName(request.name());
        category.setParentId(request.parentId());
        category.setSortOrder(request.sortOrder() == null ? 0 : request.sortOrder());
    }

    /**
     * 递归组装树节点（限制深度防止脏数据导致栈溢出）
     */
    private List<KnowledgeCategoryVO> buildCategoryChildren(
        Long parentId,
        Map<Long, List<KnowledgeCategory>> byParent,
        int depth
    ) {
        List<KnowledgeCategory> children = byParent.getOrDefault(parentId, List.of());
        List<KnowledgeCategoryVO> result = new ArrayList<>(children.size());
        for (KnowledgeCategory child : children) {
            List<KnowledgeCategoryVO> childNodes = depth >= MAX_DEPTH
                ? List.of()
                : buildCategoryChildren(child.getId(), byParent, depth + 1);
            result.add(new KnowledgeCategoryVO(
                child.getId(),
                child.getName(),
                child.getParentId(),
                child.getSortOrder(),
                childNodes
            ));
        }
        return result;
    }
}
