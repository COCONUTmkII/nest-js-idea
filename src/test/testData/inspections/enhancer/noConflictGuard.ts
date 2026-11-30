import { CanActivate, ExecutionContext, Injectable } from '@nestjs/common';

@Injectable()
export class <warning descr="Guard is not applied anywhere">AuthGuard</warning> implements CanActivate {
    canActivate(context: ExecutionContext): boolean {
        return true;
    }
}
