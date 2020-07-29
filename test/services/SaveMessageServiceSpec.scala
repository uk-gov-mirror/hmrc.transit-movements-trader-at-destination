/*
 * Copyright 2020 HM Revenue & Customs
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package services

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

import base.SpecBase
import cats.data.NonEmptyList
import connectors.MessageConnector
import generators.ModelGenerators
import models.ArrivalStatus._
import models.MessageStatus.SubmissionPending
import models.Arrival
import models.ArrivalId
import models.ArrivalStatus
import models.GoodsReleasedResponse
import models.MessageId
import models.MessageSender
import models.MessageType
import models.MovementMessageWithStatus
import models.MovementReferenceNumber
import models.SubmissionProcessingResult
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.{eq => eqTo, _}
import org.mockito.Mockito._
import org.scalacheck.Arbitrary.arbitrary
import org.scalacheck.Gen
import org.scalatest.BeforeAndAfterEach
import play.api.inject.bind
import repositories.ArrivalMovementRepository
import repositories.LockRepository
import utils.Format

import scala.concurrent.Future
import scala.util.Failure
import scala.util.Success
import scala.xml.Elem
import scala.xml.Utility.trim

class SaveMessageServiceSpec extends SpecBase with BeforeAndAfterEach with ModelGenerators {

  private val mockArrivalMovementRepository = mock[ArrivalMovementRepository]
  private val mockXmlValidationService      = mock[XmlValidationService]
  private val mockSubmitMessageService      = mock[SubmitMessageService]

  override def beforeEach = {
    super.beforeEach()
    reset(mockArrivalMovementRepository)
    reset(mockXmlValidationService)
    reset(mockSubmitMessageService)
  }

  val localDate: LocalDate         = LocalDate.now()
  val localTime: LocalTime         = LocalTime.of(1, 1)
  val localDateTime: LocalDateTime = LocalDateTime.of(localDate, localTime)

  val mrn: MovementReferenceNumber = arbitrary[MovementReferenceNumber].sample.value

  val requestXmlBody: Elem =
    <CC044A>
      <DatOfPreMES9>{Format.dateFormatted(localDate)}</DatOfPreMES9>
      <TimOfPreMES10>{Format.timeFormatted(localTime)}</TimOfPreMES10>
      <HEAHEA>
        <DocNumHEA5>{mrn.value}</DocNumHEA5>
      </HEAHEA>
    </CC044A>

  val movementMessage: MovementMessageWithStatus = MovementMessageWithStatus(
    localDateTime,
    MessageType.UnloadingRemarks,
    requestXmlBody,
    SubmissionPending,
    2
  )

  val arrivalWithOneMessage: Gen[Arrival] = for {
    arrival <- arbitrary[Arrival]
  } yield {
    arrival.copy(
      arrivalId = ArrivalId(1),
      movementReferenceNumber = mrn,
      eoriNumber = "eori",
      status = ArrivalStatus.Initialized,
      messages = NonEmptyList.one(movementMessage),
      nextMessageCorrelationId = movementMessage.messageCorrelationId,
      created = localDateTime,
      updated = localDateTime
    )
  }

  val arrival: Arrival = arrivalWithOneMessage.sample.value

  "validateXmlAndSaveMessage" - {

    "Returns Success when we successfully save a message" in {
      when(mockArrivalMovementRepository.addResponseMessage(any(), any(), any())).thenReturn(Future.successful(Success(())))
      when(mockXmlValidationService.validate(any(), any())).thenReturn(Success(()))

      val application = baseApplicationBuilder
        .overrides(
          bind[ArrivalMovementRepository].toInstance(mockArrivalMovementRepository),
          bind[XmlValidationService].toInstance(mockXmlValidationService)
        )
        .build()

      val saveMessageService = application.injector.instanceOf[SaveMessageService]

      val dateOfPrep = LocalDate.now()
      val timeOfPrep = LocalTime.of(1, 1)

      val arrivalId            = ArrivalId(1)
      val messageCorrelationId = 1
      val messageSender        = MessageSender(arrivalId, messageCorrelationId)

      val requestGoodsReleasedXmlBody =
        <CC025A>
        <DatOfPreMES9>{Format.dateFormatted(dateOfPrep)}</DatOfPreMES9>
        <TimOfPreMES10>{Format.timeFormatted(timeOfPrep)}</TimOfPreMES10>
      </CC025A>

      val result = saveMessageService.validateXmlAndSaveMessage(requestGoodsReleasedXmlBody, messageSender, GoodsReleasedResponse, GoodsReleased).futureValue

      result mustBe SubmissionProcessingResult.SubmissionSuccess
      verify(mockArrivalMovementRepository, times(1)).addResponseMessage(eqTo(arrivalId), any(), eqTo(GoodsReleased))
      verify(mockXmlValidationService, times(1)).validate(any(), any())
    }

    "return Failure when we cannot save the message" in {
      when(mockArrivalMovementRepository.addResponseMessage(any(), any(), any())).thenReturn(Future.successful(Failure(new Exception)))
      when(mockXmlValidationService.validate(any(), any())).thenReturn(Success(()))

      val application = baseApplicationBuilder
        .overrides(
          bind[ArrivalMovementRepository].toInstance(mockArrivalMovementRepository),
          bind[XmlValidationService].toInstance(mockXmlValidationService)
        )
        .build()

      val saveMessageService = application.injector.instanceOf[SaveMessageService]

      val dateOfPrep = LocalDate.now()
      val timeOfPrep = LocalTime.of(1, 1)

      val arrivalId            = ArrivalId(1)
      val messageCorrelationId = 1
      val messageSender        = MessageSender(arrivalId, messageCorrelationId)

      val requestGoodsReleasedXmlBody =
        <CC025A>
          <DatOfPreMES9>{Format.dateFormatted(dateOfPrep)}</DatOfPreMES9>
          <TimOfPreMES10>{Format.timeFormatted(timeOfPrep)}</TimOfPreMES10>
        </CC025A>

      val result = saveMessageService.validateXmlAndSaveMessage(requestGoodsReleasedXmlBody, messageSender, GoodsReleasedResponse, GoodsReleased).futureValue

      result mustBe SubmissionProcessingResult.SubmissionFailureInternal
      verify(mockArrivalMovementRepository, times(1)).addResponseMessage(any(), any(), any())
      verify(mockXmlValidationService, times(1)).validate(any(), any())
    }

    "return Failure when we cannot parse the message" in {
      when(mockXmlValidationService.validate(any(), any())).thenReturn(Failure(new Exception))

      val application = baseApplicationBuilder
        .overrides(
          bind[ArrivalMovementRepository].toInstance(mockArrivalMovementRepository),
          bind[XmlValidationService].toInstance(mockXmlValidationService)
        )
        .build()

      val saveMessageService = application.injector.instanceOf[SaveMessageService]

      val arrivalId            = ArrivalId(1)
      val messageCorrelationId = 1
      val messageSender        = MessageSender(arrivalId, messageCorrelationId)

      val requestInvalidXmlBody = <Invalid> invalid </Invalid>

      val result = saveMessageService.validateXmlAndSaveMessage(requestInvalidXmlBody, messageSender, GoodsReleasedResponse, GoodsReleased).futureValue

      result mustBe SubmissionProcessingResult.SubmissionFailureExternal
      verify(mockArrivalMovementRepository, never()).addResponseMessage(any(), any(), any())
      verify(mockXmlValidationService, times(1)).validate(any(), any())
    }

    "return Failure when we cannot parse the message due malformed time" in {
      when(mockXmlValidationService.validate(any(), any())).thenReturn(Success(()))

      val application = baseApplicationBuilder
        .overrides(
          bind[ArrivalMovementRepository].toInstance(mockArrivalMovementRepository),
          bind[XmlValidationService].toInstance(mockXmlValidationService)
        )
        .build()

      val saveMessageService = application.injector.instanceOf[SaveMessageService]

      val arrivalId            = ArrivalId(1)
      val messageCorrelationId = 1
      val messageSender        = MessageSender(arrivalId, messageCorrelationId)
      val dateOfPrep           = LocalDate.now()
      val timeOfPrep           = LocalTime.of(1, 1)

      val requestInvalidXmlBody =
        <CC025A>
        <DatOfPreMES9>{Format.dateFormatted(dateOfPrep)}</DatOfPreMES9>
        <TimOfPreMES10>{Format.timeFormatted(timeOfPrep)+ "/"}</TimOfPreMES10>
      </CC025A>

      val result = saveMessageService.validateXmlAndSaveMessage(requestInvalidXmlBody, messageSender, GoodsReleasedResponse, GoodsReleased).futureValue

      result mustBe SubmissionProcessingResult.SubmissionFailureExternal
      verify(mockArrivalMovementRepository, never()).addResponseMessage(any(), any(), any())
      verify(mockXmlValidationService, times(1)).validate(any(), any())
    }
  }

  "saveRequestMessage" - {
    "must return Accepted, add the message to the movement, send the message upstream and set the message state to SubmissionSucceeded" in {

      val captor: ArgumentCaptor[MovementMessageWithStatus] = ArgumentCaptor.forClass(classOf[MovementMessageWithStatus])

      when(mockSubmitMessageService.submitMessage(any(), any(), any(), any())(any()))
        .thenReturn(Future.successful(SubmissionProcessingResult.SubmissionSuccess))

      val application = baseApplicationBuilder
        .overrides(
          bind[SubmitMessageService].toInstance(mockSubmitMessageService)
        )
        .build()

      val saveMessageService           = application.injector.instanceOf[SaveMessageService]
      val messageType: MessageType     = Gen.oneOf(MessageType.values).sample.value
      val arrivalStatus: ArrivalStatus = Gen.oneOf(ArrivalStatus.values).sample.value
      val xml                          = requestXmlBody.copy(label = messageType.rootNode)
      val expectedMovementMessage      = movementMessage.copy(messageType = messageType, message = xml)

      val result = saveMessageService.saveRequestMessage(arrival = arrival, xml = xml, messageType = messageType, arrivalStatus = arrivalStatus)
      result.futureValue mustBe SubmissionProcessingResult.SubmissionSuccess

      verify(mockSubmitMessageService, times(1)).submitMessage(eqTo(arrival.arrivalId), eqTo(MessageId.fromIndex(1)), captor.capture(), eqTo(arrivalStatus))(
        any())
      val movement: MovementMessageWithStatus = captor.getValue
      movement.messageCorrelationId mustEqual expectedMovementMessage.messageCorrelationId
      movement.status mustEqual expectedMovementMessage.status
      movement.messageType mustEqual expectedMovementMessage.messageType
      movement.dateTime mustEqual expectedMovementMessage.dateTime
      movement.message.map(trim) mustEqual expectedMovementMessage.message.map(trim)

    }

    "must return NotFound if there is no Arrival Movement for that ArrivalId" in {
      val mockArrivalMovementRepository = mock[ArrivalMovementRepository]
      val mockMessageConnector          = mock[MessageConnector]
      val mockLockRepository            = mock[LockRepository]

      when(mockLockRepository.lock(any())).thenReturn(Future.successful(true))
      when(mockLockRepository.unlock(any())).thenReturn(Future.successful(()))
      when(mockArrivalMovementRepository.get(any())).thenReturn(Future.successful(None))

      val application = baseApplicationBuilder
        .overrides(
          bind[LockRepository].toInstance(mockLockRepository),
          bind[ArrivalMovementRepository].toInstance(mockArrivalMovementRepository),
          bind[MessageConnector].toInstance(mockMessageConnector)
        )
        .build()

      /*      running(application) {
        val request = FakeRequest(POST, routes.MessagesController.post(ArrivalId(1)).url).withXmlBody(requestXmlBody)

        val result = route(application, request).value

        status(result) mustEqual NOT_FOUND
      }*/
    }

    "must return InternalServerError if there was an internal failure when saving and sending" in {
      val mockArrivalMovementRepository = mock[ArrivalMovementRepository]
      val mockLockRepository            = mock[LockRepository]
      val mockSubmitMessageService      = mock[SubmitMessageService]

      when(mockLockRepository.lock(any())).thenReturn(Future.successful(true))
      when(mockLockRepository.unlock(any())).thenReturn(Future.successful(()))
      when(mockArrivalMovementRepository.get(any())).thenReturn(Future.successful(Some(arrival)))

      when(mockSubmitMessageService.submitMessage(any(), any(), any(), any())(any()))
        .thenReturn(Future.successful(SubmissionProcessingResult.SubmissionFailureInternal))

      val application = baseApplicationBuilder
        .overrides(
          bind[ArrivalMovementRepository].toInstance(mockArrivalMovementRepository),
          bind[LockRepository].toInstance(mockLockRepository),
          bind[SubmitMessageService].toInstance(mockSubmitMessageService)
        )
        .build()

      /*      running(application) {
        val request = FakeRequest(POST, routes.MessagesController.post(arrival.arrivalId).url).withXmlBody(requestXmlBody)

        val result = route(application, request).value

        status(result) mustEqual INTERNAL_SERVER_ERROR
      }*/
    }

    "must return BadRequest if the payload is malformed" in {
      val mockArrivalMovementRepository = mock[ArrivalMovementRepository]
      val mockLockRepository            = mock[LockRepository]

      when(mockLockRepository.lock(any())).thenReturn(Future.successful(true))
      when(mockLockRepository.unlock(any())).thenReturn(Future.successful(()))
      when(mockArrivalMovementRepository.get(any())).thenReturn(Future.successful(Some(arrival)))

      val application =
        baseApplicationBuilder
          .overrides(
            bind[LockRepository].toInstance(mockLockRepository),
            bind[ArrivalMovementRepository].toInstance(mockArrivalMovementRepository)
          )
          .build()

      /*      running(application) {
        val requestXmlBody = <CC044A><HEAHEA></HEAHEA></CC044A>

        val request = FakeRequest(POST, routes.MessagesController.post(arrival.arrivalId).url).withXmlBody(requestXmlBody)

        val result = route(application, request).value

        status(result) mustEqual BAD_REQUEST
      }*/
    }
  }
}
