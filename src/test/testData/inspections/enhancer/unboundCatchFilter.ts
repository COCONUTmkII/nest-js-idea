import { Catch, ExceptionFilter, ArgumentsHost } from '@nestjs/common';

@Catch()
export class <warning descr="Exception filter is not applied anywhere">HttpExceptionFilter</warning> implements ExceptionFilter {
    catch(exception: unknown, host: ArgumentsHost) {}
}
