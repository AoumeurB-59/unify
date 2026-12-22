package fr.unify.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import fr.unify.identity.application.LoadDemoDataUseCase;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class DemoDataConfigurationTest {

  private final ApplicationContextRunner contextRunner =
      new ApplicationContextRunner()
          .withUserConfiguration(DemoDataConfiguration.class)
          .withBean(LoadDemoDataUseCase.class, () -> mock(LoadDemoDataUseCase.class));

  @Test
  void registersRunnerInDevelopmentAndTestProfilesWhenEnabled() {
    contextRunner
        .withPropertyValues("spring.profiles.active=dev", "unify.demo.enabled=true")
        .run(context -> assertThat(context).hasSingleBean(DemoDataRunner.class));
    contextRunner
        .withPropertyValues("spring.profiles.active=test", "unify.demo.enabled=true")
        .run(context -> assertThat(context).hasSingleBean(DemoDataRunner.class));
  }

  @Test
  void enablesRunnerByDefaultWithProfileSpecificConfigurationFiles() {
    new ApplicationContextRunner()
        .withInitializer(new ConfigDataApplicationContextInitializer())
        .withUserConfiguration(DemoDataConfiguration.class)
        .withBean(LoadDemoDataUseCase.class, () -> mock(LoadDemoDataUseCase.class))
        .withPropertyValues("spring.profiles.active=dev")
        .run(context -> assertThat(context).hasSingleBean(DemoDataRunner.class));
  }

  @Test
  void doesNotRegisterRunnerInProductionProfileEvenIfPropertyEnabled() {
    contextRunner
        .withPropertyValues("spring.profiles.active=prod", "unify.demo.enabled=true")
        .run(context -> assertThat(context).doesNotHaveBean(DemoDataRunner.class));
    contextRunner
        .withPropertyValues("spring.profiles.active=dev,prod", "unify.demo.enabled=true")
        .run(context -> assertThat(context).doesNotHaveBean(DemoDataRunner.class));
    contextRunner
        .withPropertyValues("unify.demo.enabled=true")
        .run(context -> assertThat(context).doesNotHaveBean(DemoDataRunner.class));
  }

  @Test
  void doesNotRegisterRunnerWhenDisabledOrUnset() {
    contextRunner
        .withPropertyValues("spring.profiles.active=dev", "unify.demo.enabled=false")
        .run(context -> assertThat(context).doesNotHaveBean(DemoDataRunner.class));
    contextRunner
        .withPropertyValues("spring.profiles.active=test")
        .run(context -> assertThat(context).doesNotHaveBean(DemoDataRunner.class));
  }
}
