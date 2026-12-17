package com.smartfinance.services;

import com.smartfinance.dto.CategoryRequestDTO;
import com.smartfinance.dto.CategoryResponseDTO;
import com.smartfinance.entities.Category;
import com.smartfinance.repositories.CategoryRepository;
import com.smartfinance.repositories.MovementRepository;
import com.smartfinance.services.exceptions.DataBaseException;
import com.smartfinance.services.exceptions.ResourceNotFoundExcepetion;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class CategoryService {

    @Autowired
    private CategoryRepository repository;
    @Autowired
    private MovementRepository movementRepository;

    @Transactional(readOnly = true)
    public List<CategoryResponseDTO> findAll() {
        return repository.findAll().stream()
                .map(CategoryResponseDTO::new)
                .toList();
    }

    @Transactional(readOnly = true)
    public CategoryResponseDTO findById(Long id) {return new CategoryResponseDTO(findEntityById(id));}

    @Transactional
    public CategoryResponseDTO insert(CategoryRequestDTO dto) {
        Category category = new Category(null, dto.name());
        category = repository.save(category);
        return new CategoryResponseDTO(category);
    }

    @Transactional
    public void delete(Long id) {
        Category entity = findEntityById(id);
        if (movementRepository.existsByCategoryId(id)) {
            throw new DataBaseException("Category is used by an existing movement");
        }
        try {
            repository.delete(entity);
            repository.flush();
        } catch (DataIntegrityViolationException e) {
            throw new DataBaseException(e.getMessage());
        }
    }

    @Transactional
    public CategoryResponseDTO update(Long id, CategoryRequestDTO dto) {
        Category entity = findEntityById(id);
        updateData(entity, dto);
        return new CategoryResponseDTO(repository.save(entity));
    }

    private Category findEntityById(Long id) {
        return repository.findById(id).orElseThrow(() -> new ResourceNotFoundExcepetion(id));
    }

    private void updateData(Category entity, CategoryRequestDTO dto) {
        entity.setName(dto.name());
    }

}
