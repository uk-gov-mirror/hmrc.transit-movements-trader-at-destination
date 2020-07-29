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

import com.google.inject.Inject
import models.SubmissionProcessingResult._
import models.Arrival
import models.ArrivalStatus
import models.MessageResponse
import models.MessageSender
import models.MessageType
import models.SubmissionProcessingResult
import play.api.Logger
import repositories.ArrivalMovementRepository
import uk.gov.hmrc.http.HeaderCarrier
import utils.XMLTransformer

import scala.concurrent.ExecutionContext
import scala.concurrent.Future
import scala.util.Failure
import scala.util.Success
import scala.xml.NodeSeq

class SaveMessageService @Inject()(arrivalMovementRepository: ArrivalMovementRepository,
                                   arrivalMovementService: ArrivalMovementMessageService,
                                   submitMessageService: SubmitMessageService,
                                   xmlValidationService: XmlValidationService)(implicit ec: ExecutionContext) {

  def validateXmlAndSaveMessage(messageXml: NodeSeq,
                                messageSender: MessageSender,
                                messageResponse: MessageResponse,
                                arrivalStatus: ArrivalStatus): Future[SubmissionProcessingResult] =
    xmlValidationService.validate(messageXml.toString(), messageResponse.xsdFile) match {
      case Success(_) =>
        arrivalMovementService.makeMessage(messageSender.messageCorrelationId, messageResponse.messageType)(messageXml) match {
          case Some(message) =>
            arrivalMovementRepository
              .addResponseMessage(messageSender.arrivalId, message, arrivalStatus)
              .map {
                case Success(_) =>
                  Logger.info(s"Saved message successfully")
                  SubmissionSuccess
                case Failure(e) =>
                  Logger.info(s"Failed to save message $e")
                  SubmissionFailureInternal
              }
          case None =>
            Logger.info(s"Failed to save message")
            Future.successful(SubmissionFailureExternal)
        }
      case Failure(e) =>
        Logger.warn(s"Failure to validate against XSD. Exception: ${e.getMessage}")
        Future.successful(SubmissionFailureExternal)
    }

  def saveRequestMessage(arrival: Arrival, xml: NodeSeq, messageType: MessageType, arrivalStatus: ArrivalStatus)(
    implicit hc: HeaderCarrier): Future[SubmissionProcessingResult] = {
    val updatedXml = XMLTransformer.getUpdatedRequestBody(arrival.arrivalId, arrival.nextMessageCorrelationId, xml)

    arrivalMovementService
      .makeMovementMessageWithStatus(arrival.nextMessageCorrelationId, messageType)(updatedXml)
      .map {
        message =>
          submitMessageService
            .submitMessage(arrival.arrivalId, arrival.nextMessageId, message, arrivalStatus)
      }
      .getOrElse {
        Logger.warn("Invalid data: missing either DatOfPreMES9, TimOfPreMES10 or DocNumHEA5")
        Future.successful(SubmissionProcessingResult.SubmissionFailureExternal)
      }
  }
}
