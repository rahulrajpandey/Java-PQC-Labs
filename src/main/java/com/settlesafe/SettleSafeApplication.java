package com.settlesafe;

import com.settlesafe.ch02.PqcToolboxDemo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Small Java entry point used to check the setup before the book's labs begin. */
public final class SettleSafeApplication {
  private static final Logger LOGGER = LoggerFactory.getLogger(SettleSafeApplication.class);

  private SettleSafeApplication() {}

  public static void main(String[] args) {
    if (args.length == 1 && "ch02".equals(args[0])) {
      PqcToolboxDemo.main(new String[0]);
      return;
    }

    SetupStatus status = status();
    LOGGER.info(
        "Setup check started: milestone={}, javaFeatureVersion={}",
        status.milestone(),
        status.javaFeatureVersion());
    System.out.println(status.toJson());
    LOGGER.info("Setup check completed");
  }

  static SetupStatus status() {
    return new SetupStatus(
        "SettleSafe", "Java and Maven setup is running", "setup-v3", Runtime.version().feature());
  }

  record SetupStatus(String application, String message, String milestone, int javaFeatureVersion) {
    String toJson() {
      return """
          {"application":"%s","javaFeatureVersion":%d,"message":"%s","milestone":"%s"}
          """
          .formatted(application, javaFeatureVersion, message, milestone)
          .strip();
    }
  }
}
