package com.settlesafe.ch08;

import com.settlesafe.ch03.PqcPayoutEnvelopeDemo;
import com.settlesafe.ch03.PqcPayoutEnvelopeDemo.PayoutEnvelope;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.SignatureException;
import java.security.spec.NamedParameterSpec;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import javax.crypto.AEADBadTagException;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.apache.kafka.common.errors.TopicExistsException;
import org.apache.kafka.common.serialization.ByteArrayDeserializer;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Sends an encrypted, signed synthetic payout through a local Kafka broker. */
public final class PqcKafkaPayoutDemo {
  private static final Logger LOGGER = LoggerFactory.getLogger(PqcKafkaPayoutDemo.class);
  private static final String TOPIC = "settlesafe-payouts-v1";
  private static final String FORMAT_VERSION = "settlesafe-kafka-envelope-v1";
  private static final int MAGIC = 0x53535051;
  private static final int MAX_RECORD_BYTES = 1_048_576;
  private static final byte[] RECORD_KEY = "payout-2048".getBytes(StandardCharsets.UTF_8);
  private static final byte[] PAYOUT_INSTRUCTION =
      ("{\"payoutId\":\"payout-2048\",\"merchantId\":\"merchant-042\","
              + "\"amount\":\"125.50\",\"currency\":\"USD\","
              + "\"destination\":\"acct-demo-7890\"}")
          .getBytes(StandardCharsets.UTF_8);
  private static final Duration POLL_INTERVAL = Duration.ofMillis(250);
  private static final Duration DELIVERY_TIMEOUT = Duration.ofSeconds(20);

  private PqcKafkaPayoutDemo() {}

  public static void main(String[] args) {
    if (args.length != 3 || args[0].isBlank() || args[1].isBlank() || args[2].isBlank()) {
      System.err.println(
          "Usage: ch08 <kafka-bootstrap-servers> <truststore-path> <truststore-password>");
      System.exit(2);
    }
    try {
      System.out.println(runDemo(args[0], args[1], args[2]).toJson());
    } catch (Exception exception) {
      System.err.println("The Java runtime could not run the Chapter 8 Kafka demo.");
      exception.printStackTrace(System.err);
      System.exit(1);
    }
  }

  static DemoReport runDemo(
      String bootstrapServers, String trustStorePath, String trustStorePassword) throws Exception {
    KeyPair recipientKeys = PqcPayoutEnvelopeDemo.newRecipientKeyPair();
    KeyPair signingKeys = newMlDsaKeyPair();
    byte[] signedValue =
        createSignedValue(RECORD_KEY, PAYOUT_INSTRUCTION, recipientKeys, signingKeys);

    boolean tamperedSignatureRejected =
        rejectsTamperedSignature(RECORD_KEY, signedValue, recipientKeys, signingKeys);
    boolean wrongRecipientRejected = rejectsWrongRecipient(RECORD_KEY, signedValue, signingKeys);
    boolean unsupportedFormatRejected =
        rejectsUnsupportedFormat(RECORD_KEY, signedValue, recipientKeys, signingKeys);

    Properties clientProperties =
        clientProperties(bootstrapServers, trustStorePath, trustStorePassword);
    RecordMetadata sentMetadata;
    ConsumerRecord<String, byte[]> receivedRecord;
    try (AdminClient admin = AdminClient.create(clientProperties)) {
      waitForBroker(admin, bootstrapServers);
      createTopicIfMissing(admin);

      Properties consumerProperties = new Properties();
      consumerProperties.putAll(clientProperties);
      consumerProperties.put(
          ConsumerConfig.GROUP_ID_CONFIG, "settlesafe-ch08-" + UUID.randomUUID());
      consumerProperties.put(
          ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
      consumerProperties.put(
          ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, ByteArrayDeserializer.class);
      consumerProperties.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, false);
      consumerProperties.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "latest");

      Properties producerProperties = new Properties();
      producerProperties.putAll(clientProperties);
      producerProperties.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
      producerProperties.put(
          ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, ByteArraySerializer.class);
      producerProperties.put(ProducerConfig.ACKS_CONFIG, "all");
      producerProperties.put(ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG, true);
      producerProperties.put(ProducerConfig.REQUEST_TIMEOUT_MS_CONFIG, 5_000);
      producerProperties.put(ProducerConfig.DELIVERY_TIMEOUT_MS_CONFIG, 10_000);
      producerProperties.put(ProducerConfig.MAX_BLOCK_MS_CONFIG, 15_000);

      try (KafkaConsumer<String, byte[]> consumer = new KafkaConsumer<>(consumerProperties);
          KafkaProducer<String, byte[]> producer = new KafkaProducer<>(producerProperties)) {
        consumer.subscribe(List.of(TOPIC));
        awaitAssignmentAndSeekToEnd(consumer);
        ProducerRecord<String, byte[]> record =
            new ProducerRecord<>(
                TOPIC, new String(RECORD_KEY, StandardCharsets.UTF_8), signedValue);
        sentMetadata = producer.send(record).get(DELIVERY_TIMEOUT.toSeconds(), TimeUnit.SECONDS);
        receivedRecord = awaitPayoutRecord(consumer);
      }
    }

    byte[] receivedKey = receivedRecord.key().getBytes(StandardCharsets.UTF_8);
    byte[] recoveredPayout =
        consume(
            receivedKey,
            receivedRecord.value(),
            recipientKeys.getPrivate(),
            signingKeys.getPublic());
    DecodedValue decoded = decodeSignedValue(receivedRecord.value());
    boolean payoutRoundTripMatches = Arrays.equals(PAYOUT_INSTRUCTION, recoveredPayout);
    boolean plaintextVisibleInKafkaValue = contains(receivedRecord.value(), PAYOUT_INSTRUCTION);

    if (!payoutRoundTripMatches
        || plaintextVisibleInKafkaValue
        || !tamperedSignatureRejected
        || !wrongRecipientRejected
        || !unsupportedFormatRejected) {
      throw new IllegalStateException("Chapter 8 Kafka message-security check did not pass.");
    }

    LOGGER.info(
        "Kafka checks completed: topic={}, partition={}, offset={}, signatureVerified={}, tamperedSignatureRejected={}, wrongRecipientRejected={}, unsupportedFormatRejected={}",
        receivedRecord.topic(),
        receivedRecord.partition(),
        receivedRecord.offset(),
        true,
        tamperedSignatureRejected,
        wrongRecipientRejected,
        unsupportedFormatRejected);

    return new DemoReport(
        Runtime.version().feature(),
        receivedRecord.topic(),
        sentMetadata.partition(),
        sentMetadata.offset(),
        PAYOUT_INSTRUCTION.length,
        receivedRecord.value().length,
        receivedRecord.value().length - PAYOUT_INSTRUCTION.length,
        decoded.envelope().encapsulation().length,
        decoded.signature().length,
        payoutRoundTripMatches,
        true,
        plaintextVisibleInKafkaValue,
        true,
        tamperedSignatureRejected,
        wrongRecipientRejected,
        unsupportedFormatRejected);
  }

  static byte[] createSignedValue(
      byte[] recordKey, byte[] plaintext, KeyPair recipientKeys, KeyPair signingKeys)
      throws GeneralSecurityException, IOException {
    PayoutEnvelope envelope = PqcPayoutEnvelopeDemo.seal(plaintext, recipientKeys.getPublic());
    byte[] unsignedBytes = encodeUnsignedEnvelope(envelope);
    Signature signer = Signature.getInstance("ML-DSA");
    signer.initSign(signingKeys.getPrivate());
    signer.update(signatureInput(recordKey, unsignedBytes));
    return encodeSignedValue(unsignedBytes, signer.sign());
  }

  static byte[] consume(
      byte[] recordKey,
      byte[] signedValue,
      java.security.PrivateKey recipientKey,
      java.security.PublicKey signingPublicKey)
      throws GeneralSecurityException, IOException {
    DecodedValue decoded = decodeSignedValue(signedValue);
    Signature verifier = Signature.getInstance("ML-DSA");
    verifier.initVerify(signingPublicKey);
    verifier.update(signatureInput(recordKey, decoded.unsignedBytes()));
    if (!verifier.verify(decoded.signature())) {
      throw new SignatureException("Payout record signature is invalid.");
    }
    return PqcPayoutEnvelopeDemo.open(decoded.envelope(), recipientKey);
  }

  private static KeyPair newMlDsaKeyPair() throws GeneralSecurityException {
    KeyPairGenerator generator = KeyPairGenerator.getInstance("ML-DSA");
    generator.initialize(NamedParameterSpec.ML_DSA_65);
    return generator.generateKeyPair();
  }

  private static Properties clientProperties(
      String bootstrapServers, String trustStorePath, String trustStorePassword) {
    Properties properties = new Properties();
    properties.put("bootstrap.servers", bootstrapServers);
    properties.put("client.id", "settlesafe-ch08-" + UUID.randomUUID());
    properties.put("security.protocol", "SSL");
    properties.put("ssl.truststore.location", trustStorePath);
    properties.put("ssl.truststore.type", "PKCS12");
    properties.put("ssl.truststore.password", trustStorePassword);
    properties.put("ssl.endpoint.identification.algorithm", "https");
    properties.put("request.timeout.ms", 5_000);
    properties.put("default.api.timeout.ms", 5_000);
    return properties;
  }

  private static void waitForBroker(AdminClient admin, String bootstrapServers) throws Exception {
    long deadline = System.nanoTime() + Duration.ofSeconds(45).toNanos();
    Exception lastFailure = null;
    while (System.nanoTime() < deadline) {
      try {
        admin.describeCluster().nodes().get(2, TimeUnit.SECONDS);
        return;
      } catch (ExecutionException | TimeoutException exception) {
        lastFailure = exception;
        Thread.sleep(250);
      }
    }
    throw new IllegalStateException(
        "Kafka broker did not become ready at " + bootstrapServers + ".", lastFailure);
  }

  private static void createTopicIfMissing(AdminClient admin) throws Exception {
    try {
      admin
          .createTopics(List.of(new NewTopic(TOPIC, 1, (short) 1)))
          .all()
          .get(10, TimeUnit.SECONDS);
    } catch (ExecutionException exception) {
      if (!(exception.getCause() instanceof TopicExistsException)) {
        throw exception;
      }
    }
  }

  private static void awaitAssignmentAndSeekToEnd(KafkaConsumer<String, byte[]> consumer)
      throws TimeoutException {
    long deadline = System.nanoTime() + DELIVERY_TIMEOUT.toNanos();
    while (consumer.assignment().isEmpty() && System.nanoTime() < deadline) {
      consumer.poll(POLL_INTERVAL);
    }
    if (consumer.assignment().isEmpty()) {
      throw new TimeoutException("Kafka consumer did not receive a partition assignment.");
    }
    consumer.seekToEnd(consumer.assignment());
    for (var partition : consumer.assignment()) {
      consumer.position(partition);
    }
  }

  private static ConsumerRecord<String, byte[]> awaitPayoutRecord(
      KafkaConsumer<String, byte[]> consumer) throws TimeoutException {
    long deadline = System.nanoTime() + DELIVERY_TIMEOUT.toNanos();
    while (System.nanoTime() < deadline) {
      ConsumerRecords<String, byte[]> records = consumer.poll(POLL_INTERVAL);
      for (ConsumerRecord<String, byte[]> record : records) {
        if (record.key().equals(new String(RECORD_KEY, StandardCharsets.UTF_8))) {
          return record;
        }
      }
    }
    throw new TimeoutException("Kafka consumer did not receive the payout record.");
  }

  private static byte[] encodeUnsignedEnvelope(PayoutEnvelope envelope) throws IOException {
    var bytes = new ByteArrayOutputStream();
    try (var output = new DataOutputStream(bytes)) {
      output.writeInt(MAGIC);
      output.writeUTF(FORMAT_VERSION);
      output.writeUTF(envelope.version());
      output.writeUTF(envelope.kemAlgorithm());
      output.writeUTF(envelope.parameterSet());
      writeBytes(output, envelope.encapsulation());
      writeBytes(output, envelope.salt());
      writeBytes(output, envelope.nonce());
      writeBytes(output, envelope.ciphertext());
    }
    return bytes.toByteArray();
  }

  private static byte[] encodeSignedValue(byte[] unsignedBytes, byte[] signature)
      throws IOException {
    var bytes = new ByteArrayOutputStream();
    try (var output = new DataOutputStream(bytes)) {
      writeBytes(output, unsignedBytes);
      writeBytes(output, signature);
    }
    return bytes.toByteArray();
  }

  private static byte[] signatureInput(byte[] recordKey, byte[] unsignedBytes) throws IOException {
    var bytes = new ByteArrayOutputStream();
    try (var output = new DataOutputStream(bytes)) {
      writeBytes(output, recordKey);
      writeBytes(output, unsignedBytes);
    }
    return bytes.toByteArray();
  }

  private static DecodedValue decodeSignedValue(byte[] signedValue)
      throws IOException, GeneralSecurityException {
    if (signedValue == null || signedValue.length > MAX_RECORD_BYTES) {
      throw new IllegalArgumentException("Kafka payout record is missing or too large.");
    }
    try (var input = new DataInputStream(new ByteArrayInputStream(signedValue))) {
      byte[] unsignedBytes = readBytes(input);
      byte[] signature = readBytes(input);
      if (input.available() != 0 || signature.length == 0) {
        throw new IllegalArgumentException("Kafka payout record framing is invalid.");
      }
      return new DecodedValue(unsignedBytes, signature, decodeUnsignedEnvelope(unsignedBytes));
    } catch (EOFException exception) {
      throw new IllegalArgumentException("Kafka payout record framing is truncated.", exception);
    }
  }

  private static PayoutEnvelope decodeUnsignedEnvelope(byte[] unsignedBytes) throws IOException {
    try (var input = new DataInputStream(new ByteArrayInputStream(unsignedBytes))) {
      if (input.readInt() != MAGIC) {
        throw new IllegalArgumentException("Kafka payout record magic does not match.");
      }
      if (!FORMAT_VERSION.equals(input.readUTF())) {
        throw new IllegalArgumentException("Unsupported Kafka payout envelope version.");
      }
      String envelopeVersion = input.readUTF();
      String kemAlgorithm = input.readUTF();
      String parameterSet = input.readUTF();
      if (!"settlesafe-payout-v1".equals(envelopeVersion)
          || !"ML-KEM".equals(kemAlgorithm)
          || !"ML-KEM-768".equals(parameterSet)) {
        throw new IllegalArgumentException("Unsupported payout envelope algorithm or version.");
      }
      var envelope =
          new PayoutEnvelope(
              envelopeVersion,
              kemAlgorithm,
              parameterSet,
              readBytes(input),
              readBytes(input),
              readBytes(input),
              readBytes(input));
      if (input.available() != 0) {
        throw new IllegalArgumentException("Kafka payout envelope contains trailing bytes.");
      }
      return envelope;
    } catch (EOFException exception) {
      throw new IllegalArgumentException("Kafka payout envelope is truncated.", exception);
    }
  }

  private static void writeBytes(DataOutputStream output, byte[] bytes) throws IOException {
    if (bytes.length > MAX_RECORD_BYTES) {
      throw new IllegalArgumentException("Kafka payout record field is too large.");
    }
    output.writeInt(bytes.length);
    output.write(bytes);
  }

  private static byte[] readBytes(DataInputStream input) throws IOException {
    int length = input.readInt();
    if (length < 0 || length > MAX_RECORD_BYTES) {
      throw new IllegalArgumentException("Kafka payout record field length is invalid.");
    }
    byte[] bytes = input.readNBytes(length);
    if (bytes.length != length) {
      throw new EOFException("Kafka payout record field is truncated.");
    }
    return bytes;
  }

  private static boolean rejectsTamperedSignature(
      byte[] recordKey, byte[] signedValue, KeyPair recipientKeys, KeyPair signingKeys)
      throws Exception {
    byte[] changedValue = signedValue.clone();
    changedValue[changedValue.length - 1] ^= 1;
    try {
      consume(recordKey, changedValue, recipientKeys.getPrivate(), signingKeys.getPublic());
      return false;
    } catch (SignatureException expected) {
      return true;
    }
  }

  private static boolean rejectsWrongRecipient(
      byte[] recordKey, byte[] signedValue, KeyPair signingKeys) throws Exception {
    KeyPair wrongRecipientKeys = PqcPayoutEnvelopeDemo.newRecipientKeyPair();
    try {
      consume(recordKey, signedValue, wrongRecipientKeys.getPrivate(), signingKeys.getPublic());
      return false;
    } catch (AEADBadTagException expected) {
      return true;
    }
  }

  private static boolean rejectsUnsupportedFormat(
      byte[] recordKey, byte[] signedValue, KeyPair recipientKeys, KeyPair signingKeys)
      throws Exception {
    byte[] changedValue = replaceFormatVersion(signedValue, "settlesafe-kafka-envelope-v2");
    try {
      consume(recordKey, changedValue, recipientKeys.getPrivate(), signingKeys.getPublic());
      return false;
    } catch (IllegalArgumentException expected) {
      return true;
    }
  }

  static byte[] replaceFormatVersion(byte[] signedValue, String newVersion) throws IOException {
    try (var outer = new DataInputStream(new ByteArrayInputStream(signedValue))) {
      byte[] unsignedBytes = readBytes(outer);
      byte[] signature = readBytes(outer);
      try (var unsignedInput = new DataInputStream(new ByteArrayInputStream(unsignedBytes))) {
        int magic = unsignedInput.readInt();
        unsignedInput.readUTF();
        byte[] rest = unsignedInput.readAllBytes();
        var changedUnsigned = new ByteArrayOutputStream();
        try (var changedOutput = new DataOutputStream(changedUnsigned)) {
          changedOutput.writeInt(magic);
          changedOutput.writeUTF(newVersion);
          changedOutput.write(rest);
        }
        return encodeSignedValue(changedUnsigned.toByteArray(), signature);
      }
    }
  }

  private static boolean contains(byte[] value, byte[] content) {
    if (content.length > value.length) {
      return false;
    }
    for (int start = 0; start <= value.length - content.length; start++) {
      boolean matches = true;
      for (int index = 0; index < content.length; index++) {
        if (value[start + index] != content[index]) {
          matches = false;
          break;
        }
      }
      if (matches) {
        return true;
      }
    }
    return false;
  }

  private record DecodedValue(byte[] unsignedBytes, byte[] signature, PayoutEnvelope envelope) {}

  record DemoReport(
      int javaFeatureVersion,
      String topic,
      int partition,
      long offset,
      int plaintextBytes,
      int kafkaRecordValueBytes,
      int recordValueOverheadBytes,
      int encapsulationBytes,
      int signatureBytes,
      boolean payoutRoundTripMatches,
      boolean signatureVerified,
      boolean plaintextVisibleInKafkaValue,
      boolean recordKeyVisibleToBroker,
      boolean tamperedSignatureRejected,
      boolean wrongRecipientRejected,
      boolean unsupportedFormatRejected) {
    String toJson() {
      return """
          {"javaFeatureVersion":%d,"topic":"%s","partition":%d,"offset":%d,"transportSecurity":"TLS (Kafka SSL listener)","pqcEnvelope":"ML-KEM-768 + HKDF-SHA256 + AES-256-GCM","signature":"ML-DSA-65","plaintextBytes":%d,"kafkaRecordValueBytes":%d,"recordValueOverheadBytes":%d,"encapsulationBytes":%d,"signatureBytes":%d,"payoutRoundTripMatches":%b,"signatureVerified":%b,"plaintextVisibleInKafkaValue":%b,"recordKeyVisibleToBroker":%b,"tamperedSignatureRejected":%b,"wrongRecipientRejected":%b,"unsupportedFormatRejected":%b}
          """
          .formatted(
              javaFeatureVersion,
              topic,
              partition,
              offset,
              plaintextBytes,
              kafkaRecordValueBytes,
              recordValueOverheadBytes,
              encapsulationBytes,
              signatureBytes,
              payoutRoundTripMatches,
              signatureVerified,
              plaintextVisibleInKafkaValue,
              recordKeyVisibleToBroker,
              tamperedSignatureRejected,
              wrongRecipientRejected,
              unsupportedFormatRejected)
          .strip();
    }
  }
}
