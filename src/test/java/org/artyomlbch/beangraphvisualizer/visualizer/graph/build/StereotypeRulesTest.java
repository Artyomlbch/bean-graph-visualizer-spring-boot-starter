package org.artyomlbch.beangraphvisualizer.visualizer.graph.build;

import org.artyomlbch.beangraphvisualizer.visualizer.graph.build.StereotypeRules.Detection;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.build.StereotypeRules.Source;
import org.artyomlbch.beangraphvisualizer.visualizer.graph.model.Stereotype;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.RepositoryDefinition;
import org.springframework.stereotype.Controller;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.RestController;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

import static org.assertj.core.api.Assertions.assertThat;

// правило стереотипов: аннотации и репозитории Spring Data без @Repository
class StereotypeRulesTest {

    static class Pet {
    }

    // наследование через CrudRepository, как обычно и пишут
    interface PetRepository extends CrudRepository<Pet, Long> {
    }

    // напрямую от Repository, без готовых методов
    interface PetMarkerRepository extends Repository<Pet, Long> {
    }

    // наследование через свой промежуточный интерфейс
    interface BaseRepository<T> extends CrudRepository<T, Long> {
    }

    interface PetBaseRepository extends BaseRepository<Pet> {
    }

    // @RepositoryDefinition заменяет наследование от Repository
    @RepositoryDefinition(domainClass = Pet.class, idClass = Long.class)
    interface PetDefinedRepository {
        Pet findById(Long id);
    }

    // @RepositoryDefinition на родительском интерфейсе: Spring Data такие интерфейсы тоже считает репозиториями.
    // @Inherited здесь не помогает, в Java он действует только для классов
    @RepositoryDefinition(domainClass = Pet.class, idClass = Long.class)
    interface DefinedBaseRepository {
    }

    interface PetInheritedDefinitionRepository extends DefinedBaseRepository {
    }

    // аннотация есть, правило не нужно, результат тот же
    @org.springframework.stereotype.Repository
    interface AnnotatedPetRepository extends CrudRepository<Pet, Long> {
    }

    // имя похоже на репозиторий, но к Spring Data отношения не имеет
    interface PetLookupRepository {
        Pet find(Long id);
    }

    // явная аннотация важнее правила
    @Service
    static class PetServiceImplementingRepository implements Repository<Pet, Long> {
    }

    @Test
    void repositoryExtendingCrudRepositoryIsRepository() {
        assertThat(StereotypeRules.stereotypeOf(PetRepository.class)).isEqualTo(Stereotype.REPOSITORY);
    }

    @Test
    void repositoryExtendingMarkerInterfaceIsRepository() {
        assertThat(StereotypeRules.stereotypeOf(PetMarkerRepository.class)).isEqualTo(Stereotype.REPOSITORY);
    }

    @Test
    void repositoryExtendingOwnBaseInterfaceIsRepository() {
        assertThat(StereotypeRules.stereotypeOf(PetBaseRepository.class)).isEqualTo(Stereotype.REPOSITORY);
    }

    @Test
    void repositoryWithRepositoryDefinitionIsRepository() {
        assertThat(StereotypeRules.stereotypeOf(PetDefinedRepository.class)).isEqualTo(Stereotype.REPOSITORY);
    }

    @Test
    void repositoryDefinitionOnParentInterfaceIsFound() {
        assertThat(StereotypeRules.stereotypeOf(PetInheritedDefinitionRepository.class)).isEqualTo(Stereotype.REPOSITORY);
    }

    @Test
    void annotatedRepositoryIsRepository() {
        assertThat(StereotypeRules.stereotypeOf(AnnotatedPetRepository.class)).isEqualTo(Stereotype.REPOSITORY);
    }

    @Test
    void nameAloneDoesNotMakeRepository() {
        assertThat(StereotypeRules.isSpringDataRepository(PetLookupRepository.class)).isFalse();
        assertThat(StereotypeRules.stereotypeOf(PetLookupRepository.class)).isEqualTo(Stereotype.UNKNOWN);
    }

    @Test
    void explicitStereotypeWinsOverSpringDataRule() {
        assertThat(StereotypeRules.isSpringDataRepository(PetServiceImplementingRepository.class)).isTrue();
        assertThat(StereotypeRules.stereotypeOf(PetServiceImplementingRepository.class)).isEqualTo(Stereotype.SERVICE);
    }

    @Test
    void plainClassIsNotRepository() {
        assertThat(StereotypeRules.stereotypeOf(Pet.class)).isEqualTo(Stereotype.UNKNOWN);
    }

    // Источник метки и via

    // своя аннотация, которая несет стереотип сервиса
    @Retention(RetentionPolicy.RUNTIME)
    @Service
    @interface UseCase {
    }

    @UseCase
    static class PlaceOrder {
    }

    @RestController
    static class PetApi {
    }

    // стереотип на родителе тоже находится, via - аннотация родителя
    @Controller
    static class BaseController {
    }

    static class InheritedController extends BaseController {
    }

    // контроллер проверяется раньше конфигурации
    @Configuration
    @Controller
    static class ControllerAndConfiguration {
    }

    @Test
    void customAnnotationIsVia() {
        assertThat(StereotypeRules.detect(PlaceOrder.class))
                .isEqualTo(new Detection(Stereotype.SERVICE, Source.ANNOTATION, UseCase.class.getName()));
    }

    @Test
    void restControllerIsViaForController() {
        assertThat(StereotypeRules.detect(PetApi.class))
                .isEqualTo(new Detection(Stereotype.CONTROLLER, Source.ANNOTATION, RestController.class.getName()));
    }

    @Test
    void stereotypeOnSuperclassIsFound() {
        assertThat(StereotypeRules.detect(InheritedController.class))
                .isEqualTo(new Detection(Stereotype.CONTROLLER, Source.ANNOTATION, Controller.class.getName()));
    }

    @Test
    void firstStereotypeInOrderWins() {
        assertThat(StereotypeRules.stereotypeOf(ControllerAndConfiguration.class)).isEqualTo(Stereotype.CONTROLLER);
    }

    @Test
    void springDataViaIsNearestSpringDataInterface() {
        assertThat(StereotypeRules.detect(PetRepository.class))
                .isEqualTo(new Detection(Stereotype.REPOSITORY, Source.SPRING_DATA, CrudRepository.class.getName()));
        assertThat(StereotypeRules.detect(PetBaseRepository.class))
                .isEqualTo(new Detection(Stereotype.REPOSITORY, Source.SPRING_DATA, CrudRepository.class.getName()));
        assertThat(StereotypeRules.detect(PetMarkerRepository.class))
                .isEqualTo(new Detection(Stereotype.REPOSITORY, Source.SPRING_DATA, Repository.class.getName()));
    }

    @Test
    void repositoryDefinitionIsVia() {
        assertThat(StereotypeRules.detect(PetInheritedDefinitionRepository.class))
                .isEqualTo(new Detection(Stereotype.REPOSITORY, Source.SPRING_DATA, RepositoryDefinition.class.getName()));
    }

    @Test
    void annotationWinsOverSpringDataInDetection() {
        assertThat(StereotypeRules.detect(AnnotatedPetRepository.class))
                .isEqualTo(new Detection(Stereotype.REPOSITORY, Source.ANNOTATION,
                        org.springframework.stereotype.Repository.class.getName()));
    }

    @Test
    void nothingFoundIsNull() {
        assertThat(StereotypeRules.detect(Pet.class)).isNull();
    }
}
