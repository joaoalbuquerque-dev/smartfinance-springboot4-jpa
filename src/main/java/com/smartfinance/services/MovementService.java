package com.smartfinance.services;

import com.smartfinance.dto.InstallmentRequestDTO;
import com.smartfinance.dto.MovementCategoryRequestDTO;
import com.smartfinance.dto.MovementRequestDTO;
import com.smartfinance.dto.MovementResponseDTO;
import com.smartfinance.entities.*;
import com.smartfinance.entities.enums.InstallmentStatus;
import com.smartfinance.entities.enums.TransactionType;
import com.smartfinance.repositories.AccountRepository;
import com.smartfinance.repositories.CategoryRepository;
import com.smartfinance.repositories.MovementCategoryRepository;
import com.smartfinance.repositories.MovementRepository;
import com.smartfinance.services.exceptions.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;

@Service
public class MovementService {

    @Autowired
    private MovementRepository repository;
    @Autowired
    private MovementCategoryRepository movementCategoryRepository;
    @Autowired
    private AccountRepository accountRepository;
    @Autowired
    private CategoryRepository categoryRepository;
    @Autowired
    private UserService userService;

    @Transactional(readOnly = true)
    public List<MovementResponseDTO> findAll() {
        User user = userService.authenticated();
        return repository.findByAccount_User_Id(user.getId()).stream()
                .map(MovementResponseDTO::new)
                .toList();
    }

    @Transactional(readOnly = true)
    public MovementResponseDTO findById(Long id) {
        User user = userService.authenticated();
       Movement movement = repository.findByIdAndAccount_User_Id(id, user.getId()).orElseThrow(()-> new ResourceNotFoundExcepetion(id));
       return new MovementResponseDTO(movement);
    }

    @Transactional
    public MovementResponseDTO insert(MovementRequestDTO dto) {
        Movement obj = fromRequest(dto);
        validateAmountCategories(obj);
        Account account = obj.getAccount();

        if (!obj.getInstallments().isEmpty()) {
            calculateInstallmentAmounts(obj);
            calculateInstallmentsDueData(obj);
        }
        validateInstallment(obj);

        if (obj.getInstallments().isEmpty()) {

            if (obj.getTransactionType() == TransactionType.EXPENSE) {
                account.setBalance(account.getBalance().subtract(obj.getAmount()));
            }
            else if (obj.getTransactionType() == TransactionType.INCOME) {
                account.setBalance(account.getBalance().add(obj.getAmount()));
            }
        }
        repository.save(obj);
        accountRepository.save(account);

        for(MovementCategory mc : obj.getMovementCategories()) {
            mc.setMovement(obj);
            movementCategoryRepository.save(mc);
         }
        return new MovementResponseDTO(obj);
    }

    @Transactional
    public void delete(Long id) {
        Movement movement = findEntityById(id);

        boolean hasPaidInstallment = movement.getInstallments().stream()
                .anyMatch(installment -> installment.getStatus() == InstallmentStatus.PAID);

        if (hasPaidInstallment) {
            throw new InvalidMovementException("Delete the payments before deleting this movement");
        }
        if (movement.getInstallments().isEmpty()) {
            reverseBalance(movement.getAccount(), movement.getTransactionType(), movement.getAmount());
        }
        repository.delete(movement);
    }

    @Transactional
    public MovementResponseDTO update(Long id, MovementRequestDTO dto) {
        Movement obj = fromRequest(dto);

        Movement entity = findEntityById(id);

        validateAccountUnchanged(entity, obj);
        validateAmountCategories(obj);

        if (entity.getInstallments().stream()
                .anyMatch(installment -> installment.getStatus() == InstallmentStatus.PAID)) {
            throw new InvalidInstallmentException(
                    "Cannot update a movement with paid installments"
            );
        }

        boolean wasInstallmentMovement = !entity.getInstallments().isEmpty();
        TransactionType oldType = entity.getTransactionType();
        BigDecimal oldAmount = entity.getAmount();

        prepareAndValidateInstallments(obj);
        boolean isInstallmentMovement = !obj.getInstallments().isEmpty();

        if (!wasInstallmentMovement) {
            reverseBalance(entity.getAccount(), oldType, oldAmount);
        }

        updateData(entity, obj);
        synchronizeInstallments(entity, obj);
        synchronizeCategories(entity, obj);

        if (!isInstallmentMovement) {
            applyBalance(entity.getAccount(),
                    entity.getTransactionType(), entity.getAmount());
        }

        return new MovementResponseDTO(repository.save(entity));
    }

    private Movement findEntityById(Long id) {
        User user = userService.authenticated();
        return repository.findByIdAndAccount_User_Id(id, user.getId())
                .orElseThrow(() -> new ResourceNotFoundExcepetion(id));
    }

    private Movement fromRequest(MovementRequestDTO dto) {
        if (dto == null) {
            throw new InvalidMovementException("Movement cannot be null");
        }

        Account account = findAccountById(dto.accountId());
        Movement movement = new Movement(null, dto.description(), dto.amount(),
                dto.transactionDate(), dto.transactionType(), account);

        addCategories(movement, dto.categories());
        addInstallments(movement, dto.installments());

        return movement;
    }

    private Account findAccountById(Long accountId) {
        User user = userService.authenticated();
        return accountRepository.findByIdAndUserId(accountId, user.getId())
                .orElseThrow(() -> new ResourceNotFoundExcepetion(accountId));
    }

    private Category findCategoryById(Long categoryId) {
        User user = userService.authenticated();

        return categoryRepository.findAvailableById(categoryId, user.getId())
                .orElseThrow(() -> new ResourceNotFoundExcepetion(categoryId));
    }

    private void addCategories(Movement movement, List<MovementCategoryRequestDTO> categories) {
        if (categories == null) {
            return;
        }
        Set<Long> categoryIds = new HashSet<>();

        for (MovementCategoryRequestDTO categoryRequest : categories) {
            if (!categoryIds.add(categoryRequest.categoryId())) {
                throw new InvalidMovementCategoryException(
                        "Category cannot be duplicated");
            }
            Category category = findCategoryById(categoryRequest.categoryId());
            movement.getMovementCategories().add(new MovementCategory(movement, category, categoryRequest.amount()));
        }
    }

    private void addInstallments(Movement movement, List<InstallmentRequestDTO> installments) {
        if (installments == null) {
            return;
        }

        for (InstallmentRequestDTO installmentRequest : installments) {
            movement.getInstallments().add(new Installment(null, installmentRequest.number(), null,
                    installmentRequest.dueDate(), InstallmentStatus.PENDING, movement));
        }
    }

    private void updateData(Movement entity, Movement obj) {
        entity.setDescription(obj.getDescription());
        entity.setTransactionDate(obj.getTransactionDate());
        entity.setTransactionType(obj.getTransactionType());
        entity.setAmount(obj.getAmount());
    }

    private void validateAccountUnchanged(Movement entity, Movement obj) {
        Long currentAccountId = entity.getAccount().getId();
        Long requestedAccountId = obj.getAccount().getId();

        if (!Objects.equals(currentAccountId, requestedAccountId)) {
            throw new InvalidMovementException(
                    "Changing the account of an existing movement is not allowed"
            );
        }
    }

    private void prepareAndValidateInstallments(Movement obj) {
        if (obj.getInstallments().isEmpty()) {
            return;
        }

        calculateInstallmentAmounts(obj);
        calculateInstallmentsDueData(obj);
        validateInstallment(obj);
    }

    private void synchronizeInstallments(Movement entity, Movement obj) {
        entity.getInstallments().removeIf(current ->
                obj.getInstallments().stream().noneMatch(desired -> desired.getNumber().equals(current.getNumber())));

        for (Installment desired : obj.getInstallments()) {
            Installment current = entity.getInstallments().stream().filter(installment ->
                            installment.getNumber().equals(desired.getNumber())).findFirst().orElse(null);

            if (current != null) {
                current.setAmount(desired.getAmount());
                current.setDueDate(desired.getDueDate());
            } else {
                Installment newInstallment = new Installment();
                newInstallment.setNumber(desired.getNumber());
                newInstallment.setAmount(desired.getAmount());
                newInstallment.setDueDate(desired.getDueDate());
                newInstallment.setStatus(InstallmentStatus.PENDING);
                newInstallment.setMovement(entity);

                entity.getInstallments().add(newInstallment);
            }
        }
    }

    private void synchronizeCategories(Movement entity, Movement obj) {
        Map<Long, MovementCategory> currentCategories = new HashMap<>();

        for (MovementCategory current : entity.getMovementCategories()) {
            currentCategories.put(current.getCategory().getId(), current);
        }

        for (MovementCategory requested : obj.getMovementCategories()) {
            Long categoryId = requested.getCategory().getId();

            Category category = requested.getCategory();

            MovementCategory current = currentCategories.remove(categoryId);

            if (current != null) {
                current.setAmount(requested.getAmount());
            } else {
                MovementCategory newMovementCategory =
                        new MovementCategory(entity, category, requested.getAmount());

                entity.getMovementCategories().add(newMovementCategory);
                movementCategoryRepository.save(newMovementCategory);
            }
        }

        List<MovementCategory> removedCategories = new ArrayList<>(currentCategories.values());

        if (!removedCategories.isEmpty()) {
            entity.getMovementCategories().removeAll(removedCategories);
            movementCategoryRepository.deleteAll(removedCategories);
        }
    }

    private void reverseBalance(Account account, TransactionType transactionType, BigDecimal amount) {
        if (transactionType == TransactionType.EXPENSE) {
            account.setBalance(account.getBalance().add(amount));
        } else if (transactionType == TransactionType.INCOME) {
            account.setBalance(account.getBalance().subtract(amount));
        }
    }

    private void applyBalance(Account account, TransactionType transactionType, BigDecimal amount) {
        if (transactionType == TransactionType.EXPENSE) {
            account.setBalance(account.getBalance().subtract(amount));
        } else if (transactionType == TransactionType.INCOME) {
            account.setBalance(account.getBalance().add(amount));
        }
    }

    private void validateAmountCategories(Movement obj) {
        BigDecimal totalCategories = BigDecimal.ZERO;

        for (MovementCategory mc : obj.getMovementCategories()) {
            totalCategories = totalCategories.add(mc.getAmount());
        }
        if (totalCategories.compareTo(obj.getAmount()) != 0) {
            throw new InvalidAmountException("The amounts don't match.");
        }
     }

    private void validateInstallment(Movement obj) {

        if (obj.getInstallments().isEmpty()) {
            return;
        }
        BigDecimal totalAmountInstallments = BigDecimal.ZERO;
        Set<Integer> numbers = new HashSet<>();

        for (Installment installment : obj.getInstallments()) {
            if (installment.getAmount().signum() <= 0) {
                throw new InvalidAmountException("Installment amount must be greater than zero");
            }
            //numero duplicado
            if (!numbers.add(installment.getNumber())) {
                throw new InvalidInstallmentException("Duplicate installment number");
            }
            //soma das parcelas
            totalAmountInstallments = totalAmountInstallments.add(installment.getAmount());

        }
        //valida soma das parcelas
        if (totalAmountInstallments.compareTo(obj.getAmount()) != 0) {
            throw new InvalidAmountException("The installment amounts don't match the movement amount");
        }
        for (int i = 0; i < obj.getInstallments().size(); i++) {
            Installment installment = obj.getInstallments().get(i);

            //valida sequência das parcelas
            if (installment.getNumber() == null || installment.getNumber() != i + 1) {
                throw new InvalidInstallmentException("Installment numbers must be sequential");
            }
        }

        for (int i = 1; i < obj.getInstallments().size(); i++) {

            Installment current = obj.getInstallments().get(i);
            Installment previous = obj.getInstallments().get(i - 1);

            if (!current.getDueDate().isAfter(previous.getDueDate())) {
                throw new InvalidInstallmentException("Installment due dates must be in ascending order");
            }
        }
    }

    private void calculateInstallmentAmounts(Movement obj) {

        int count = obj.getInstallments().size();
        BigDecimal installmentAmount = obj.getAmount().divide(BigDecimal.valueOf(count), 2, RoundingMode.DOWN);
        if (installmentAmount.signum() <= 0) {
            throw new InvalidAmountException("Amount is too small for the number of installments");
        }
        int remainingCents = obj.getAmount().subtract(installmentAmount.multiply(BigDecimal.valueOf(count)))
                .movePointRight(2).intValueExact();
        for (int i = 0; i < count; i++) {

            BigDecimal amount = i >= count - remainingCents
                    ? installmentAmount.add(new BigDecimal("0.01")) : installmentAmount;
            obj.getInstallments().get(i).setAmount(amount);
        }
    }

    private void calculateInstallmentsDueData(Movement obj) {
        LocalDate firstDate = obj.getInstallments().getFirst().getDueDate();

        for (int i = 0; i < obj.getInstallments().size(); i++) {
            Installment installment = obj.getInstallments().get(i);

            installment.setDueDate(firstDate.plusMonths(i));

        }
    }
}
