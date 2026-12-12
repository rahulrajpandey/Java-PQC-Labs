package com.settlesafe;

import com.settlesafe.ch02.PqcToolboxDemo;
import com.settlesafe.ch03.PqcPayoutEnvelopeDemo;
import com.settlesafe.ch04.PqcDigitalSignatureDemo;
import com.settlesafe.ch05.PqcHybridEnvelopeDemo;
import com.settlesafe.ch06.PqcKeyStoreDemo;
import com.settlesafe.ch07.PqcTlsApiDemo;
import com.settlesafe.ch08.PqcKafkaPayoutDemo;
import com.settlesafe.ch09.SettleSafeHttpService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Java entry point for the setup check and the chapter labs. */
public final class SettleSafeApplication {
  private static final Logger LOGGER = LoggerFactory.getLogger(SettleSafeApplication.class);

  private SettleSafeApplication() {}

  public static void main(String[] args) {
    if (args.length == 1 && "serve".equals(args[0])) {
      SettleSafeHttpService.serve();
      return;
    }
    if (args.length == 1 && "ch02".equals(args[0])) {
      PqcToolboxDemo.main(new String[0]);
      return;
    }
    if (args.length == 1 && "ch03".equals(args[0])) {
      PqcPayoutEnvelopeDemo.main(new String[0]);
      return;
    }
    if (args.length == 1 && "ch04".equals(args[0])) {
      PqcDigitalSignatureDemo.main(new String[0]);
      return;
    }
    if (args.length == 1 && "ch05".equals(args[0])) {
      PqcHybridEnvelopeDemo.main(new String[0]);
      return;
    }
    if (args.length == 3 && "ch06".equals(args[0])) {
      PqcKeyStoreDemo.main(new String[] {args[1], args[2]});
      return;
    }
    if (args.length == 5 && "ch07".equals(args[0])) {
      PqcTlsApiDemo.main(new String[] {args[1], args[2], args[3], args[4]});
      return;
    }
    if (args.length == 4 && "ch08".equals(args[0])) {
      PqcKafkaPayoutDemo.main(new String[] {args[1], args[2], args[3]});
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
