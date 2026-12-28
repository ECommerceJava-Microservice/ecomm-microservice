package com.ecomm.productservice.category.service.impl;

import com.ecomm.productservice.category.dto.request.CategoryRequest;
import com.ecomm.productservice.category.dto.response.CategoryResponse;
import com.ecomm.productservice.category.entity.Category;
import com.ecomm.productservice.category.exception.CategoryAlreadyExistsException;
import com.ecomm.productservice.category.exception.CategoryNotFoundException;
import com.ecomm.productservice.category.mapper.CategoryMapper;
import com.ecomm.productservice.category.repository.CategoryRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CategoryServiceImplTest {

    @Spy
    private CategoryMapper categoryMapper = Mappers.getMapper(CategoryMapper.class);
    @Mock
    private CategoryRepository categoryRepository;

    @InjectMocks
    private CategoryServiceImpl categoryService;

    private void mockSaveAssigningId(UUID newId) {
        when(categoryRepository.save(any(Category.class))).thenAnswer(invocation -> {
            Category category = invocation.getArgument(0);
            if (category.getCategoryId() == null) {
                category.setCategoryId(newId);
            }
            return category;
        });
    }

    @Test
    void createCategory_shouldThrowAlreadyExists_whenNameIsTaken() {
        // given
        when(categoryRepository.existsByCategoryName("Telefonlar")).thenReturn(true);

        // when + then
        assertThatThrownBy(() -> categoryService.createCategory(new CategoryRequest("Telefonlar", null)))
                .isInstanceOf(CategoryAlreadyExistsException.class);

        verify(categoryRepository, never()).save(any());
    }

    @Test
    void createCategory_shouldBuildRootPath_whenParentIsMissing() {
        // given
        UUID newId = UUID.randomUUID();
        when(categoryRepository.existsByCategoryName("Telefonlar")).thenReturn(false);
        mockSaveAssigningId(newId);

        // when
        categoryService.createCategory(new CategoryRequest("Telefonlar", null));

        // then
        ArgumentCaptor<Category> captor = ArgumentCaptor.forClass(Category.class);
        verify(categoryRepository, times(2)).save(captor.capture());
        assertThat(captor.getValue().getPath()).isEqualTo(newId + "/");
    }

    @Test
    void createCategory_shouldAppendToParentPath_whenParentExists() {
        // given
        UUID parentId = UUID.randomUUID();
        UUID newId = UUID.randomUUID();
        Category parent = Category.builder().categoryId(parentId).categoryName("Elektronika").path(parentId + "/").build();
        when(categoryRepository.existsByCategoryName("Telefonlar")).thenReturn(false);
        mockSaveAssigningId(newId);
        when(categoryRepository.findById(parentId)).thenReturn(Optional.of(parent));

        // when
        categoryService.createCategory(new CategoryRequest("Telefonlar", parentId));

        // then
        ArgumentCaptor<Category> captor = ArgumentCaptor.forClass(Category.class);
        verify(categoryRepository, times(2)).save(captor.capture());
        assertThat(captor.getValue().getPath()).isEqualTo(parentId + "/" + newId + "/");
    }

    @Test
    void createCategory_shouldThrowNotFound_whenParentDoesNotExist() {
        // given
        UUID parentId = UUID.randomUUID();
        when(categoryRepository.existsByCategoryName("Telefonlar")).thenReturn(false);
        mockSaveAssigningId(UUID.randomUUID());
        when(categoryRepository.findById(parentId)).thenReturn(Optional.empty());

        // when + then
        assertThatThrownBy(() -> categoryService.createCategory(new CategoryRequest("Telefonlar", parentId)))
                .isInstanceOf(CategoryNotFoundException.class);
    }

    @Test
    void updateCategory_shouldClearParent_whenCategoryBecomesRoot() {
        // given
        UUID oldParentId = UUID.randomUUID();
        UUID categoryId = UUID.randomUUID();
        Category category = Category.builder()
                .categoryId(categoryId)
                .categoryName("Telefonlar")
                .parentId(oldParentId)
                .path(oldParentId + "/" + categoryId + "/")
                .build();
        when(categoryRepository.existsByCategoryNameAndCategoryIdNot("Telefonlar", categoryId)).thenReturn(false);
        when(categoryRepository.findById(categoryId)).thenReturn(Optional.of(category));
        when(categoryRepository.save(category)).thenReturn(category);

        // when
        CategoryResponse response = categoryService.updateCategory(new CategoryRequest("Telefonlar", null), categoryId);

        // then
        assertThat(category.getPath()).isEqualTo(categoryId + "/");
        assertThat(category.getParentId()).isNull();
        assertThat(response.parentId()).isNull();
    }

    @Test
    void getCategoryTree_shouldNestChildUnderParent() {
        // given
        UUID rootId = UUID.randomUUID();
        Category root = Category.builder().categoryId(rootId).categoryName("Elektronika").path(rootId + "/").build();
        Category child = Category.builder().categoryId(UUID.randomUUID()).categoryName("Telefonlar")
                .parentId(rootId).path(rootId + "/child/").build();
        when(categoryRepository.findAll()).thenReturn(List.of(root, child));

        // when
        List<CategoryResponse> tree = categoryService.getCategoryTree();

        // then
        assertThat(tree).hasSize(1);
        assertThat(tree.getFirst().categoryName()).isEqualTo("Elektronika");
        assertThat(tree.getFirst().children()).extracting(CategoryResponse::categoryName).containsExactly("Telefonlar");
    }
}
