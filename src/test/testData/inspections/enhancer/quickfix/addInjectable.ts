import { CanActivate, ExecutionContext } from '@nestjs/common';

export class Auth<caret>Guard implements CanActivate {
    constructor(private readonly mirror: unknown) {}
    canActivate(context: ExecutionContext): boolean {
        return true;
    }
}
