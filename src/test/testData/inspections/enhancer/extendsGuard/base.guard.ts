import { CanActivate, ExecutionContext } from '@nestjs/common';

export class BaseGuard implements CanActivate {
    canActivate(context: ExecutionContext): boolean {
        return true;
    }
}
